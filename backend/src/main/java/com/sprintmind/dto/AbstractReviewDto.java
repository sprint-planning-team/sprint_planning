package com.sprintmind.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.List;

public final class AbstractReviewDto {
    private AbstractReviewDto() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReviewableTask(
            String id,
            String module,
            String title,
            String description,
            String taskType,
            String priority,
            String complexity,
            List<String> requiredSkills,
            double estimatedHours,
            int storyPoints,
            List<String> dependencies,
            List<String> acceptanceCriteria,
            boolean inferredRequirement,
            String reviewStatus, // PENDING | APPROVED | REJECTED
            List<String> risks
    ) {}

    public record AbstractRecordDto(
            String id,
            String projectName,
            String originalFilename,
            String fileType,
            String extractedText,
            int characterCount,
            String status,
            ProjectPlanResponse.ProjectOverview projectOverview,
            ProjectPlanResponse.RequirementsAnalysis requirementsAnalysis,
            List<String> assumptions,
            List<ReviewableTask> generatedTasks,
            List<String> approvedTaskIds,
            String providerUsed,
            String modelUsed,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record AnalyzeRequest(
            String abstractId,
            String projectName,
            String abstractText,
            Integer totalProjectDurationWeeks,
            Integer sprintDurationWeeks,
            Double bufferPercentage,
            String preferredProvider
    ) {}

    public record TaskReviewUpdateRequest(
            String title,
            String description,
            String module,
            String priority,
            String complexity,
            List<String> requiredSkills,
            Double estimatedHours,
            Integer storyPoints,
            List<String> dependencies,
            String reviewStatus // PENDING | APPROVED | REJECTED
    ) {}

    public record GenerateSprintFromAbstractRequest(
            String abstractId,
            String sprintName,
            String sprintGoal,
            Integer durationWeeks,
            Double bufferPercentage,
            List<String> approvedTaskIds,
            List<String> employeeIds,
            AllocationWeights weights,
            String preferredProvider
    ) {}
}
