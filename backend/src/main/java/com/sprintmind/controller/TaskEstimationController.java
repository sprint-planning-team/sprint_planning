package com.sprintmind.controller;

import com.sprintmind.dto.BacklogItemDto;
import com.sprintmind.dto.TaskEstimationDto;
import com.sprintmind.service.BacklogService;
import com.sprintmind.service.TaskEstimationService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class TaskEstimationController {

    private final TaskEstimationService estimationService;
    private final BacklogService backlogService;

    public TaskEstimationController(TaskEstimationService estimationService, BacklogService backlogService) {
        this.estimationService = estimationService;
        this.backlogService = backlogService;
    }

    @PostMapping("/tasks/estimate")
    public TaskEstimationDto.EstimateResult estimate(@RequestBody TaskEstimationDto.Request request) {
        return estimationService.estimateTask(request);
    }

    @PutMapping("/backlog/{id}/estimate")
    public BacklogItemDto manualOverride(
            @PathVariable String id,
            @RequestBody TaskEstimationDto.ManualOverrideRequest request
    ) {
        return backlogService.applyManualOverride(id, request);
    }
}
