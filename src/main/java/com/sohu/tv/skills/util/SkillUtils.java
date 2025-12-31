package com.sohu.tv.skills.util;

import com.sohu.tv.skills.domain.SkillMetadata;
import com.sohu.tv.skills.exception.SkillValidationError;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class SkillUtils {

    private static final Pattern FRONT_MATTER_PATTERN = Pattern.compile("^---\\s*\\n(.*?)\\n---\\s*\\n(.*)", Pattern.DOTALL);

    public static String slugify(String value) {
        String cleaned = value.strip().toLowerCase().replaceAll("[^a-zA-Z0-9]+", "-");
        cleaned = cleaned.replaceAll("^-+|-+$", "");
        return cleaned.isEmpty() ? "skill" : cleaned;
    }

    public static Map.Entry<SkillMetadata, String> parseSkillMd(Path path) throws IOException {
        String raw = Files.readString(path);
        return parseSkillMdContent(raw, path.toString());
    }

    public static Map.Entry<SkillMetadata, String> parseSkillMdContent(String content, String sourceName) {
        Matcher match = FRONT_MATTER_PATTERN.matcher(content);
        if (!match.find()) {
            throw new SkillValidationError(sourceName + " must begin with YAML front matter delimited by '---'.");
        }

        String frontMatter = match.group(1);
        String body = match.group(2);

        Yaml yaml = new Yaml();
        Map<String, Object> data;
        try {
            data = yaml.load(frontMatter);
        } catch (Exception e) {
            throw new SkillValidationError("Unable to parse YAML in " + sourceName + ": " + e.getMessage());
        }

        if (data == null) {
             data = Collections.emptyMap();
        }

        String name = String.valueOf(data.getOrDefault("name", "")).strip();
        String description = String.valueOf(data.getOrDefault("description", "")).strip();

        if (name.isEmpty()) {
            throw new SkillValidationError("Front matter in " + sourceName + " is missing 'name'.");
        }
        if (description.isEmpty()) {
            throw new SkillValidationError("Front matter in " + sourceName + " is missing 'description'.");
        }

        Object allowedObj = data.get("allowed-tools");
        if (allowedObj == null) {
            allowedObj = data.get("allowed_tools");
        }

        List<String> allowedList;
        if (allowedObj instanceof String) {
            allowedList = Stream.of(((String) allowedObj).split(","))
                    .map(String::strip)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toList());
        } else if (allowedObj instanceof List) {
            allowedList = ((List<?>) allowedObj).stream()
                    .map(String::valueOf)
                    .map(String::strip)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toList());
        } else {
            allowedList = Collections.emptyList();
        }

        Map<String, Object> extra = data.entrySet().stream()
                .filter(entry -> !List.of("name", "description", "license", "allowed-tools", "allowed_tools").contains(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        String license = data.containsKey("license") ? String.valueOf(data.get("license")).strip() : null;

        SkillMetadata metadata = new SkillMetadata(name, description, license, allowedList, extra);
        return Map.entry(metadata, body.stripLeading());
    }
}
