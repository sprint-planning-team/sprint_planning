package com.sprintmind.controller;

import com.sprintmind.repository.BacklogItemRepository;
import com.sprintmind.repository.EmployeeRepository;
import com.sprintmind.repository.SprintRepository;
import com.sprintmind.service.AiSprintPlannerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class SystemController {

    private final AiSprintPlannerService aiPlannerService;
    private final EmployeeRepository employeeRepository;
    private final BacklogItemRepository backlogItemRepository;
    private final SprintRepository sprintRepository;

    public SystemController(
            AiSprintPlannerService aiPlannerService,
            EmployeeRepository employeeRepository,
            BacklogItemRepository backlogItemRepository,
            SprintRepository sprintRepository
    ) {
        this.aiPlannerService = aiPlannerService;
        this.employeeRepository = employeeRepository;
        this.backlogItemRepository = backlogItemRepository;
        this.sprintRepository = sprintRepository;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "UP");
        result.put("service", "sprintmind-backend");
        result.put("ai", aiPlannerService.getProviderStatus());
        result.put("counts", Map.of(
                "employees", employeeRepository.count(),
                "backlogItems", backlogItemRepository.count(),
                "sprints", sprintRepository.count()
        ));
        return result;
    }
}
