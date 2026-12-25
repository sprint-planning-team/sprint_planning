package com.sprintmind.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;

public record SprintGenerateRequest(
        String sprintName,
        String sprintGoal,
        @Min(1) @Max(6) Integer durationWeeks,
        @Min(0) @Max(40) Double bufferPercentage,
        List<String> employeeIds,
        List<String> backlogItemIds,
        String preferredProvider,
        AllocationWeights weights
) {
    /** Backward-compatible constructor. */
    public SprintGenerateRequest(
            String sprintName,
            String sprintGoal,
            Integer durationWeeks,
            Double bufferPercentage,
            List<String> employeeIds,
            List<String> backlogItemIds,
            String preferredProvider
    ) {
        this(sprintName, sprintGoal, durationWeeks, bufferPercentage, employeeIds, backlogItemIds, preferredProvider, null);
    }
}
