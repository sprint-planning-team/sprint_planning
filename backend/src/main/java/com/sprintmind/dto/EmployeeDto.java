package com.sprintmind.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record EmployeeDto(
        String id,
        @NotBlank String name,
        @NotBlank String role,
        @NotBlank String experienceLevel,
        @DecimalMin("0.0") double maxCapacityHours,
        List<SkillEntry> skills,
        String avatarColor
) {}
