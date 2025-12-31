package com.sohu.tv.skills.server;

import com.google.gson.Gson;
import com.sohu.tv.skills.domain.Skill;
import com.sohu.tv.skills.domain.SkillResourceMetadata;
import com.sohu.tv.skills.exception.SkillError;
import com.sohu.tv.skills.registry.SkillRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.sohu.tv.skills.constant.Constants.RESOURCE_SKILLS_PREFIX;

@Configuration
@Slf4j
public class McpServerConfiguration {

    private static final Path DEFAULT_SKILLS_ROOT = Paths.get(System.getProperty("user.home") + "/tmp", "skills");

    private final Gson gson = new Gson();

    @Bean
    public SkillRegistry skillRegistry() {
        // TODO: You might want to make the root path configurable via properties
        SkillRegistry registry = new SkillRegistry(DEFAULT_SKILLS_ROOT);
        registry.load();
        return registry;
    }

    @Bean
    public List<ToolCallback> skillsToolCallbacks(SkillRegistry registry) {
        List<ToolCallback> callbacks = new ArrayList<>();

        // Register resource tool
        callbacks.add(createResourceToolCallback(registry));

        // Register skill tools
        for (Skill skill : registry.getSkills()) {
            List<SkillResourceMetadata> resources = getSkillResources(skill);
            callbacks.add(createSkillToolCallback(skill, resources));
        }

        return callbacks;
    }

    private ToolCallback createResourceToolCallback(SkillRegistry registry){
        return FunctionToolCallback.builder("fetch_resource",
                    (Function<FetchResourceRequest, String>) fetchResourceRequest -> {
                        log.info("fetch_resource invoked for URI: {}", fetchResourceRequest.resourceUri);
                        if (fetchResourceRequest.resourceUri == null || fetchResourceRequest.resourceUri.isEmpty()) {
                            return "Error: resourceUri is required";
                        }
                        try {
                            return gson.toJson(fetchResourceJson(registry, fetchResourceRequest.resourceUri));
                        } catch (Exception e) {
                            log.error("Unexpected error fetching resource {}: {}", fetchResourceRequest.resourceUri, e.getMessage());
                            return "Error: unexpected error: " + e.getMessage();
                        }
                })
                .description("""
                        [FALLBACK ONLY] Fetch a skill resource by URI.
                        IMPORTANT: Only use this if your client does NOT support
                        native MCP resource fetching. If your client supports MCP
                        resources, use the native resource fetching mechanism
                        instead. This tool only supports URIs in the format:
                        resource://skills/{skill-slug}/{path}. Resource URIs are
                        provided in skill tool responses under the 'resources'
                        field.
                        """)
                .inputType(FetchResourceRequest.class)
                .build();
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

                            return gson.toJson(response);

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

    private Map<String, Object> fetchResourceJson(SkillRegistry registry, String resourceUri) {
        if (!resourceUri.startsWith(RESOURCE_SKILLS_PREFIX)) {
            return makeErrorResource(resourceUri, "unsupported URI prefix");
        }

        String remainder = resourceUri.substring(RESOURCE_SKILLS_PREFIX.length());
        String[] parts = remainder.split("/", 2);
        if (parts.length != 2) {
            return makeErrorResource(resourceUri, "invalid resource URI format");
        }

        String slug = java.net.URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
        String relPathStr = java.net.URLDecoder.decode(parts[1], StandardCharsets.UTF_8);

        try {
            Skill skill = registry.get(slug);
            byte[] data = skill.openBytes(relPathStr);
            String content;
            String encoding;
            try {
                content = new String(data, StandardCharsets.UTF_8);
                encoding = "utf-8";
            } catch (Exception e) {
                content = Base64.getEncoder().encodeToString(data);
                encoding = "base64";
            }

            return Map.of(
                    "uri", resourceUri,
                    "name", slug + "/" + relPathStr,
                    "mime_type", detectMimeType(relPathStr),
                    "content", content,
                    "encoding", encoding
            );

        } catch (Exception e) {
            return makeErrorResource(resourceUri, "failed to read resource: " + e.getMessage());
        }
    }

    private Map<String, Object> makeErrorResource(String resourceUri, String message) {
        return Map.of(
                "uri", resourceUri,
                "name", "invalid resource",
                "mime_type", "text/plain",
                "content", "Error: " + message,
                "encoding", "utf-8"
        );
    }

    public record FetchResourceRequest(String resourceUri) { }

    public record SkillRequest(String task) { }
}
