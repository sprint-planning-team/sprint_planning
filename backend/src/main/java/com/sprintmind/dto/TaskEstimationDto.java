package com.sprintmind.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

public final class TaskEstimationDto {
    private TaskEstimationDto() {}

    public record Request(
            String backlogItemId,
            String title,
            String description,
            List<String> requiredSkills,
            List<String> dependencies,
            String expectedFunctionality,
            Boolean forceOverrideManual,
            Boolean persistToBacklog,
            String preferredProvider
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EstimateResult(
            String complexity,         // LOW | MEDIUM | HIGH
            int storyPoints,           // Fibonacci: 1, 2, 3, 5, 8, 13
            double estimatedHours,
            List<String> requiredSkills,
            List<String> risks,
            String reason,
            String providerUsed,
            boolean skippedDueToManualOverride
    ) {}

    public record ManualOverrideRequest(
            String complexity,
            Integer storyPoints,
            Double estimatedHours,
            Double actualHours,
            Boolean approved
    ) {}
}
