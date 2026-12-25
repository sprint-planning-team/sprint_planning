package com.sprintmind.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Strict Structured JSON Output contract for internal LLM sprint planning.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiSprintPlanResponse(
        @JsonProperty("sprint_name") String sprintName,
        @JsonProperty("sprint_goal") String sprintGoal,
        @JsonProperty("allocations") List<PlannedAllocation> allocations,
        @JsonProperty("team_utilization") List<TeamUtilization> teamUtilization,
        @JsonProperty("unassigned_tasks") List<UnassignedTask> unassignedTasks,
        @JsonProperty("risks_and_warnings") List<String> risksAndWarnings
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlannedAllocation(
            @JsonProperty("task_id") String taskId,
            @JsonProperty("task_title") String taskTitle,
            @JsonProperty("assigned_employee_id") String assignedEmployeeId,
            @JsonProperty("assigned_employee_name") String assignedEmployeeName,
            @JsonProperty("estimated_hours") double estimatedHours,
            @JsonProperty("allocation_reason") String allocationReason
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TeamUtilization(
            @JsonProperty("employee_id") String employeeId,
            @JsonProperty("employee_name") String employeeName,
            @JsonProperty("allocated_hours") double allocatedHours,
            @JsonProperty("max_capacity_hours") double maxCapacityHours,
            @JsonProperty("utilization_percentage") int utilizationPercentage
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UnassignedTask(
            @JsonProperty("task_id") String taskId,
            @JsonProperty("reason") String reason
    ) {}
}
