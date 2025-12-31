package com.sohu.tv.skills.server;

import com.sohu.tv.skills.domain.Skill;
import com.sohu.tv.skills.domain.SkillResourceMetadata;
import com.sohu.tv.skills.exception.SkillError;
import com.sohu.tv.skills.registry.SkillRegistry;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.sohu.tv.skills.constant.Constants.RESOURCE_SKILLS_PREFIX;

@Configuration
@Slf4j
public class McpServerConfiguration {

    @Value("${skills.root:skills}")
    private String skillsRootPath;

    private final JsonMapper jsonMapper = new JsonMapper();

    @Bean
    public SkillRegistry skillRegistry() {
        SkillRegistry registry = new SkillRegistry(Path.of(skillsRootPath));
        registry.load();
        return registry;
    }

    @Bean
    public List<ToolCallback> skillsToolCallbacks(SkillRegistry registry) {
        List<ToolCallback> callbacks = new ArrayList<>();

        // Register skill tools
        for (Skill skill : registry.getSkills()) {
            List<SkillResourceMetadata> resources = getSkillResources(skill);
            callbacks.add(createSkillToolCallback(skill, resources));
        }

        return callbacks;
    }

    @Bean
    public List<McpStatelessServerFeatures.SyncResourceSpecification> myResources(SkillRegistry registry) {
        List<McpStatelessServerFeatures.SyncResourceSpecification> specifications = new ArrayList<>();

        for (Skill skill : registry.getSkills()) {
            Iterator<String> it = skill.iterResourcePaths();
            while (it.hasNext()) {
                String relPathStr = it.next();
                SkillResourceMetadata metadata = createSkillResourceMetadata(skill, relPathStr);

                var resource = McpSchema.Resource.builder()
                        .uri(metadata.getUri())
                        .name(metadata.getName())
                        .mimeType(metadata.getMimeType())
                        .build();

                var spec = new McpStatelessServerFeatures.SyncResourceSpecification(resource, (_, _) -> {
                    try {
                        byte[] data = skill.openBytes(relPathStr);
                        try {
                            String text = new String(data, StandardCharsets.UTF_8);
                            return new McpSchema.ReadResourceResult(
                                    List.of(new McpSchema.TextResourceContents(metadata.getUri(), metadata.getMimeType(), text))
                            );
                        } catch (Exception e) {
                            String base64 = Base64.getEncoder().encodeToString(data);
                            return new McpSchema.ReadResourceResult(
                                    List.of(new McpSchema.BlobResourceContents(metadata.getUri(), metadata.getMimeType(), base64))
                            );
                        }
                    } catch (IOException e) {
                        throw new RuntimeException("Failed to read resource '" + relPathStr + "' from skill: " + e.getMessage(), e);
                    }
                });
                specifications.add(spec);
            }
        }
        return specifications;
    }

    private ToolCallback createSkillToolCallback(Skill skill, List<SkillResourceMetadata> resources) {
        String toolName = skill.getSlug();
        String description = formatToolDescription(skill);
        return FunctionToolCallback.builder(toolName,
                (Function<SkillRequest, String>) skillRequest -> {
                        log.info("Skill {} tool invoked task={}", skill.getSlug(), skillRequest.task);

                        try {
                            if (skillRequest.task == null || skillRequest.task.isBlank()) {
                                throw new SkillError("The 'task' parameter must be a non-empty string.");
                            }

                            String instructions = skill.readBody();
                            List<Map<String, String>> resourceEntries = resources.stream()
                                    .map(r -> Map.of("uri", r.getUri(), "name", r.getName(),
                                            "mime_type", r.getMimeType() != null ? r.getMimeType() : ""))
                                    .collect(Collectors.toList());

                            Map<String, Object> response = new HashMap<>();
                            response.put("skill", skill.getSlug());
                            response.put("task", skillRequest.task);
                            response.put("metadata", Map.of("name", skill.getMetadata().getName(),
                                    "description", skill.getMetadata().getDescription(),
                                    "license", skill.getMetadata().getLicense() != null ? skill.getMetadata().getLicense() : "",
                                    "allowed_tools", skill.getMetadata().getAllowedTools(),
                                    "extra", skill.getMetadata().getExtra()));
                            response.put("resources", resourceEntries);
                            response.put("instructions", instructions);
                            response.put("usage", """
                            HOW TO USE THIS SKILL:
                            
                            1. READ the instructions carefully - they contain
                               specialized guidance for completing the task.
                            
                            2. UNDERSTAND the context:
                               - The 'task' field contains the specific request
                               - The 'metadata.allowed_tools' list specifies which
                                 tools to use when applying this skill (if specified,
                                 respect these constraints)
                               - The 'resources' array lists additional files
                            
                            3. APPLY the skill instructions to complete the task:
                               - Follow the instructions as your primary guidance
                               - Use judgment to adapt instructions to the task
                               - Instructions are authored by skill creators and may
                                 contain domain-specific expertise, best practices,
                                 or specialized techniques
                            
                            4. ACCESS resources when needed:
                               - If instructions reference additional files or you
                                 need them, retrieve from the MCP server
                               - PREFERRED: Use native MCP resource fetching if your
                                 client supports it (use URIs from 'resources' field)
                               - FALLBACK: If your client lacks MCP resource support,
                                 call the fetch_resource tool with the URI. Example:
                                 fetch_resource(resourceUri="resource://skills/...")
                            
                            5. RESPECT constraints:
                               - If 'metadata.allowed_tools' is specified and
                                 non-empty, prefer using only those tools when
                                 executing the skill instructions
                               - This helps ensure the skill works as intended
                            
                            Remember: Skills are specialized instruction sets
                            created by experts. They provide domain knowledge and
                            best practices you can apply to user tasks.
                            """.strip());

                            return jsonMapper.writeValueAsString(response);

                        } catch (Exception e) {
                            log.error("Skill {} invocation failed: {}", skill.getSlug(), e.getMessage());
                            return "Error: " + e.getMessage();
                        }
                    })
                .inputType(SkillRequest.class)
                .description(description).build();
    }

    private List<SkillResourceMetadata> getSkillResources(Skill skill) {
        List<SkillResourceMetadata> metadata = new ArrayList<>();
        Iterator<String> it = skill.iterResourcePaths();
        while (it.hasNext()) {
            String relPathStr = it.next();
            metadata.add(createSkillResourceMetadata(skill, relPathStr));
        }
        return metadata;
    }

    private SkillResourceMetadata createSkillResourceMetadata(Skill skill, String relPathStr) {
        String slugEncoded = URLEncoder.encode(skill.getSlug(), StandardCharsets.UTF_8);
        String pathEncoded = URLEncoder.encode(relPathStr, StandardCharsets.UTF_8).replace("%2F", "/");
        String uri = RESOURCE_SKILLS_PREFIX + slugEncoded + "/" + pathEncoded;
        String name = skill.getSlug() + "/" + relPathStr;
        String mimeType = detectMimeType(relPathStr);
        return new SkillResourceMetadata(uri, name, mimeType);
    }

    private String formatToolDescription(Skill skill) {
        String description = skill.getMetadata().getDescription().strip();
        return "[SKILL] " + description + " - Invoke this to receive specialized instructions and for this task.";
    }

    private String detectMimeType(String filePath) {
        try {
            String type = Files.probeContentType(Path.of(filePath));
            return type != null ? type : "application/octet-stream";
        } catch (IOException e) {
            return "application/octet-stream";
        }
    }

    public record SkillRequest(String task) { }
}
