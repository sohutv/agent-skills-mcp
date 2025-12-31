package com.sohu.tv.skills.domain;

import lombok.Getter;

@Getter
public class SkillResourceMetadata {

    private final String uri;

    private final String name;

    private final String mimeType;

    public SkillResourceMetadata(String uri, String name, String mimeType) {
        this.uri = uri;
        this.name = name;
        this.mimeType = mimeType;
    }

}
