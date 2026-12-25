package com.sprintmind.dto;

public record RiskFlagDto(
        String type,        // OVERLOADED_MEMBER | UNASSIGNED_TASK | DEPENDENCY_RISK | SKILL_GAP | BUFFER_EXCEEDED
        String severity,    // HIGH | MEDIUM | LOW
        String title,
        String description,
        String referenceId  // taskId or employeeId
) {}
