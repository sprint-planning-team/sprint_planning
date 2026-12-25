package com.sprintmind.dto;

import java.util.List;
import java.util.Map;

public record TaskAllocationDto(
        String id,
        String sprintId,
        String backlogItemId,
        String taskTitle,
        String taskDescription,
        String priority,
        String complexity,
        List<String> requiredSkills,
        List<String> dependencies,
        String assignedEmployeeId,
        String assignedEmployeeName,
        String assignedEmployeeRole,
        String assignedEmployeeAvatarColor,
        double estimatedHours,
        Double actualHours,
        int storyPoints,
        String allocationReason,
        int skillMatchScore,
        double allocationScore,
        Map<String, Double> scoreBreakdown,
        String status,
        boolean blocked,
        boolean delayed,
        boolean manuallyOverridden,
        String previousEmployeeId
) {}
