package com.sohu.tv.skills.exception;

public class SkillValidationError extends SkillError {

    public SkillValidationError(String message) {
        super(message, "validation_error");
    }

}
