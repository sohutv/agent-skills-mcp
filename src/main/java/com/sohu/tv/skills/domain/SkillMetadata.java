package com.sohu.tv.skills.domain;

import lombok.Getter;
import lombok.ToString;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Getter
@ToString
public class SkillMetadata {

    private final String name;

    private final String description;

    private final String license;

    private final List<String> allowedTools;

    private final Map<String, Object> extra;

    public SkillMetadata(String name, String description, String license, List<String> allowedTools, Map<String, Object> extra) {
        this.name = name;
        this.description = description;
        this.license = license;
        this.allowedTools = allowedTools != null ? List.copyOf(allowedTools) : Collections.emptyList();
        this.extra = extra != null ? Map.copyOf(extra) : Collections.emptyMap();
    }

}
