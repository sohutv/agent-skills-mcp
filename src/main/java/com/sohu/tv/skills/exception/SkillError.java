package com.sohu.tv.skills.exception;

import lombok.Getter;

@Getter
public class SkillError extends RuntimeException {

    private final String code;

    public SkillError(String message) {
        this(message, "skill_error");
    }

    public SkillError(String message, String code) {
        super(message);
        this.code = code;
    }

}
