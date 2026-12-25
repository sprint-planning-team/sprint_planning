package com.sprintmind.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record BacklogItemDto(
        String id,
        @NotBlank String title,
        String description,
        @NotBlank String priority,
        List<String> requiredSkills,
        @DecimalMin("0.5") double estimatedHours,
        @Min(0) int storyPoints,
        List<String> dependencies,
        String status,
        String complexity,
        String aiEstimatedComplexity,
        Integer aiEstimatedStoryPoints,
        Double aiEstimatedHours,
        String aiEstimationReason,
        List<String> aiRisks,
        Boolean estimateManuallyOverridden,
        Boolean estimateApproved,
        Double actualHours,
        String sourceAbstractId
) {
    /** Backward-compatible constructor for existing callers/CSV import. */
    public BacklogItemDto(
            String id,
            String title,
            String description,
            String priority,
            List<String> requiredSkills,
            double estimatedHours,
            int storyPoints,
            List<String> dependencies,
            String status
    ) {
        this(id, title, description, priority, requiredSkills, estimatedHours, storyPoints, dependencies, status,
                null, null, null, null, null, List.of(), false, false, null, null);
    }
}
