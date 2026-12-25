package com.sprintmind.dto;

import jakarta.validation.constraints.NotBlank;

public record SkillEntry(
        @NotBlank String name,
        @NotBlank String level // Beginner, Intermediate, Expert
) {
    public String displayLabel() {
        return name + ": " + level;
    }
}
