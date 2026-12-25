package com.sprintmind.controller;

import com.sprintmind.dto.AllocationWeights;
import com.sprintmind.dto.AnalyticsDtos.*;
import com.sprintmind.service.EmployeeAllocationService;
import com.sprintmind.service.SprintAnalyticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class AnalyticsController {

    private final SprintAnalyticsService analyticsService;
    private final EmployeeAllocationService allocationService;

    public AnalyticsController(SprintAnalyticsService analyticsService, EmployeeAllocationService allocationService) {
        this.analyticsService = analyticsService;
        this.allocationService = allocationService;
    }

    @GetMapping("/analytics/overview")
    public OverviewMetrics overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String sprintId
    ) {
        return analyticsService.getOverview(from, to, sprintId);
    }

    @GetMapping("/analytics/employees")
    public List<EmployeeMetric> employees(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String sprintId
    ) {
        return analyticsService.getEmployeeMetrics(from, to, sprintId);
    }

    @GetMapping("/analytics/sprints")
    public List<SprintMetric> sprints(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String sprintId
    ) {
        return analyticsService.getSprintMetrics(from, to, sprintId);
    }

    @GetMapping("/analytics/tasks")
    public TaskMetricSummary tasks() {
        return analyticsService.getTaskMetrics();
    }

    @GetMapping("/allocation/weights")
    public AllocationWeights defaultWeights() {
        return allocationService.getDefaultWeights();
    }
}
