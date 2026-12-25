package com.sprintmind.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record SprintResponseDto(
        String id,
        String name,
        String goal,
        int durationWeeks,
        double bufferPercentage,
        double totalTeamCapacity,
        double effectiveCapacity,
        double totalAllocatedHours,
        int totalStoryPoints,
        int completedStoryPoints,
        Double actualHoursTotal,
        String status,
        LocalDate startDate,
        LocalDate targetEndDate,
        LocalDate actualEndDate,
        String aiProviderUsed,
        String aiModelUsed,
        String aiSummary,
        List<TaskAllocationDto> allocations,
        List<String> unassignedTaskIds,
        List<BacklogItemDto> unassignedTasks,
        List<RiskFlagDto> riskFlags,
        List<EmployeeDto> teamMembers,
        String rawPrompt,
        String rawAiResponse,
        Instant createdAt
) {}
