package com.sprintmind.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;

public record ProjectPlanRequest(
        @NotBlank String projectName,
        @NotBlank String projectAbstract,
        @Min(1) @Max(52) Integer totalProjectDurationWeeks,
        @Min(1) @Max(6) Integer sprintDurationWeeks,
        @Min(0) @Max(40) Double bufferPercentage,
        List<String> employeeIds,
        Map<String, Double> existingWorkloadByEmployee,
        String preferredProvider,
        Boolean persistToWorkspace
) {}
