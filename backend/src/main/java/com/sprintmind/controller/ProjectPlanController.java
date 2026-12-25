package com.sprintmind.controller;

import com.sprintmind.dto.ProjectPlanRequest;
import com.sprintmind.dto.ProjectPlanResponse;
import com.sprintmind.service.AbstractToSprintService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/projects")
public class ProjectPlanController {

    private final AbstractToSprintService abstractToSprintService;

    public ProjectPlanController(AbstractToSprintService abstractToSprintService) {
        this.abstractToSprintService = abstractToSprintService;
    }

    @PostMapping("/plan")
    public ProjectPlanResponse generateFromAbstract(@Valid @RequestBody ProjectPlanRequest request) {
        return abstractToSprintService.generateProjectPlan(request);
    }

    @GetMapping("/plan/schema")
    public Map<String, Object> getSchema() {
        return abstractToSprintService.getSchemaDescriptor();
    }
}
