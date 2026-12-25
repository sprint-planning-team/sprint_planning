package com.sprintmind.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class AnalyticsDtos {
    private AnalyticsDtos() {}

    public record OverviewMetrics(
            int totalSprints,
            int completedSprints,
            int activeSprints,
            int delayedSprints,
            Double averageCompletionRate,
            int totalTasks,
            int completedTasks,
            int blockedTasks,
            Double averageEstimatedVsActualRatio,
            boolean hasActualHoursData,
            boolean hasHistoricalSprints,
            List<SprintTrendPoint> sprintTrends,
            Map<String, Long> tasksByComplexity,
            Map<String, Long> tasksByPriority,
            Map<String, Long> tasksByStatus
    ) {}

    public record EmployeeMetric(
            String employeeId,
            String employeeName,
            String role,
            String experienceLevel,
            String avatarColor,
            double maxCapacityHours,
            double allocatedHours,
            Double actualHours,
            int utilizationPercentage,
            int tasksAssigned,
            int tasksCompleted,
            int tasksPending,
            int tasksBlocked
    ) {}

    public record SprintMetric(
            String sprintId,
            String sprintName,
            String status,
            LocalDate startDate,
            LocalDate targetEndDate,
            LocalDate actualEndDate,
            int totalStoryPoints,
            int completedStoryPoints,
            double completionRate,
            double allocatedHours,
            double effectiveCapacity,
            Double actualHoursTotal,
            Integer latestDelayProbability,
            String latestRiskLevel,
            int taskCount,
            int completedTaskCount,
            int blockedTaskCount
    ) {}

    public record SprintTrendPoint(
            String sprintId,
            String sprintName,
            int plannedStoryPoints,
            int completedStoryPoints,
            double completionRate,
            Integer delayProbability,
            String status
    ) {}

    public record TaskMetricSummary(
            int totalTasks,
            Map<String, Long> byComplexity,
            Map<String, Long> byPriority,
            Map<String, Long> byStatus,
            Double averageEstimatedHours,
            Double averageActualHours,
            int tasksWithActualHours,
            List<TaskVarianceRow> varianceSamples
    ) {}

    public record TaskVarianceRow(
            String taskId,
            String title,
            String complexity,
            double estimatedHours,
            double actualHours,
            double varianceHours
    ) {}
}
