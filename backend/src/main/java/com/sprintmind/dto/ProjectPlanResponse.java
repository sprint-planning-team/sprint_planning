package com.sprintmind.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Strict Structured JSON Output contract for Abstract-to-Sprint Planning.
 * Directly deserializable from Gemini/OpenAI structured JSON responses.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProjectPlanResponse(
        ProjectOverview projectOverview,
        RequirementsAnalysis requirementsAnalysis,
        List<String> assumptions,
        List<GeneratedTask> generatedBacklog,
        List<PlannedSprint> sprints,
        List<TaskAssignment> employeeAllocations,
        List<UnassignedEntry> unassignedTasks,
        CapacitySummary capacitySummary,
        List<ProjectRisk> riskFlags,
        String overallSummary,
        PlanMetadata metadata
) {
    public enum PlanStatus {
        READY,
        NEEDS_CLARIFICATION
    }

    public enum TaskType {
        DEVELOPMENT,
        TESTING,
        INTEGRATION,
        DEVOPS,
        DOCUMENTATION
    }

    public enum RiskType {
        OVER_ALLOCATION,
        MISSING_SKILL,
        DEPENDENCY_CONFLICT,
        UNREALISTIC_ESTIMATE,
        CAPACITY_VIOLATION,
        UNASSIGNED_TASK,
        MISSING_REQUIREMENT
    }

    public enum RiskSeverity {
        HIGH,
        MEDIUM,
        LOW
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProjectOverview(
            String projectName,
            String summary,
            int totalDurationWeeks,
            int sprintDurationWeeks,
            int totalSprints,
            double bufferPercentage,
            String planStatus, // READY | NEEDS_CLARIFICATION
            List<String> clarificationQuestions
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModuleDefinition(
            String name,
            String description,
            List<String> dependencies
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RequirementsAnalysis(
            List<String> objectives,
            List<String> functionalRequirements,
            List<String> nonFunctionalRequirements,
            List<ModuleDefinition> modules,
            List<String> userRoles,
            List<String> technicalRequirements,
            List<String> externalIntegrations,
            List<String> moduleDependencies
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GeneratedTask(
            String id,
            String module,
            String title,
            String description,
            String taskType, // DEVELOPMENT | TESTING | INTEGRATION | DEVOPS | DOCUMENTATION
            String priority, // High | Medium | Low
            List<String> requiredSkills,
            double estimatedHours,
            int storyPoints,
            List<String> dependencies,
            List<String> acceptanceCriteria
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlannedSprint(
            int sprintNumber,
            String sprintId,
            String sprintName,
            String sprintGoal,
            int durationWeeks,
            List<String> taskIds,
            double totalAllocatedHours,
            double effectiveCapacityHours,
            double testingAndIntegrationReserveHours,
            int totalStoryPoints
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TaskAssignment(
            String taskId,
            int sprintNumber,
            String assignedEmployeeId,
            String assignedEmployeeName,
            int skillMatchScore,
            double estimatedAllocatedHours,
            String allocationReason,
            boolean flaggedException,
            String exceptionReason
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UnassignedEntry(
            String taskId,
            String taskTitle,
            String reason
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmployeeUtilizationSummary(
            String employeeId,
            String employeeName,
            double existingWorkloadHours,
            double maxCapacityPerSprint,
            double totalAllocatedHours,
            int utilizationPercentage
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CapacitySummary(
            double totalTeamCapacityPerSprint,
            double effectiveCapacityPerSprint,
            double totalProjectEffectiveCapacity,
            double totalAllocatedHours,
            double bufferPercentage,
            List<EmployeeUtilizationSummary> utilizationByEmployee
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProjectRisk(
            String type,     // RiskType enum name
            String severity, // HIGH | MEDIUM | LOW
            String title,
            String description,
            String mitigation,
            String referenceId
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlanMetadata(
            String providerUsed,
            String modelUsed,
            boolean persistedToWorkspace,
            List<String> persistedTaskIds,
            List<String> persistedSprintIds,
            String rawPrompt,
            String rawAiResponse
    ) {}

    public ProjectPlanResponse withMetadata(PlanMetadata newMeta) {
        return new ProjectPlanResponse(
                projectOverview,
                requirementsAnalysis,
                assumptions,
                generatedBacklog,
                sprints,
                employeeAllocations,
                unassignedTasks,
                capacitySummary,
                riskFlags,
                overallSummary,
                newMeta
        );
    }
}
