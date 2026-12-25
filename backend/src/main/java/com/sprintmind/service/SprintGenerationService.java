package com.sprintmind.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.config.AiProperties;
import com.sprintmind.dto.*;
import com.sprintmind.dto.AbstractReviewDto.GenerateSprintFromAbstractRequest;
import com.sprintmind.dto.AbstractReviewDto.ReviewableTask;
import com.sprintmind.entity.ProjectAbstractRecord;
import com.sprintmind.entity.Sprint;
import com.sprintmind.entity.TaskAllocation;
import com.sprintmind.repository.ProjectAbstractRepository;
import com.sprintmind.repository.SprintRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/**
 * Generates an optimized Sprint strictly from USER-APPROVED tasks extracted from a project abstract
 * and USER-SELECTED employees, delegating assignment to the weighted EmployeeAllocationService.
 */
@Service
public class SprintGenerationService {

    private final AbstractAnalysisService abstractAnalysisService;
    private final ProjectAbstractRepository abstractRepository;
    private final BacklogService backlogService;
    private final EmployeeService employeeService;
    private final EmployeeAllocationService allocationService;
    private final SprintRepository sprintRepository;
    private final SprintService sprintService;
    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;

    public SprintGenerationService(
            AbstractAnalysisService abstractAnalysisService,
            ProjectAbstractRepository abstractRepository,
            BacklogService backlogService,
            EmployeeService employeeService,
            EmployeeAllocationService allocationService,
            SprintRepository sprintRepository,
            SprintService sprintService,
            AiProperties aiProperties,
            ObjectMapper objectMapper
    ) {
        this.abstractAnalysisService = abstractAnalysisService;
        this.abstractRepository = abstractRepository;
        this.backlogService = backlogService;
        this.employeeService = employeeService;
        this.allocationService = allocationService;
        this.sprintRepository = sprintRepository;
        this.sprintService = sprintService;
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SprintResponseDto generateFromAbstract(GenerateSprintFromAbstractRequest request) {
        if (request.abstractId() == null || request.abstractId().isBlank()) {
            throw new IllegalArgumentException("abstractId is required.");
        }
        ProjectAbstractRecord record = abstractAnalysisService.getEntity(request.abstractId().trim());
        List<ReviewableTask> allTasks = abstractAnalysisService.readTasks(record.getGeneratedTasksJson());

        Set<String> approvedSet = (request.approvedTaskIds() != null && !request.approvedTaskIds().isEmpty())
                ? new HashSet<>(request.approvedTaskIds())
                : allTasks.stream().filter(t -> "APPROVED".equalsIgnoreCase(t.reviewStatus()))
                        .map(ReviewableTask::id).collect(java.util.stream.Collectors.toSet());

        if (approvedSet.isEmpty()) {
            throw new IllegalArgumentException("Approve at least one task before generating a sprint from the abstract.");
        }

        List<EmployeeDto> allEmployees = employeeService.findAll();
        List<EmployeeDto> selectedEmployees = (request.employeeIds() == null || request.employeeIds().isEmpty())
                ? allEmployees
                : allEmployees.stream().filter(e -> request.employeeIds().contains(e.id())).toList();

        if (selectedEmployees.isEmpty()) {
            throw new IllegalArgumentException("Select at least one employee before generating a sprint.");
        }

        // Persist approved tasks into the live backlog
        List<BacklogItemDto> persistedTasks = new ArrayList<>();
        for (ReviewableTask rt : allTasks) {
            if (!approvedSet.contains(rt.id())) continue;
            String uniqueId = record.getId() + "-" + rt.id();
            BacklogItemDto saved = backlogService.upsert(new BacklogItemDto(
                    uniqueId,
                    rt.title(),
                    rt.description(),
                    rt.priority(),
                    rt.requiredSkills(),
                    rt.estimatedHours(),
                    rt.storyPoints(),
                    rt.dependencies().stream().map(d -> record.getId() + "-" + d).toList(),
                    "PLANNED",
                    rt.complexity(),
                    rt.complexity(),
                    rt.storyPoints(),
                    rt.estimatedHours(),
                    "Generated from abstract " + record.getProjectName(),
                    rt.risks(),
                    false,
                    true,
                    null,
                    record.getId()
            ));
            persistedTasks.add(saved);
        }

        int durationWeeks = request.durationWeeks() != null ? request.durationWeeks() : 2;
        double bufferPct = request.bufferPercentage() != null ? request.bufferPercentage() : aiProperties.getBufferPercentage();

        EmployeeAllocationService.PlanOutcome outcome = allocationService.allocateTasks(
                selectedEmployees, persistedTasks, bufferPct, request.weights());

        double totalCap = selectedEmployees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectiveCap = Math.round(totalCap * (1.0 - bufferPct / 100.0) * 10.0) / 10.0;

        String sprintId = "SPR-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String sprintName = (request.sprintName() != null && !request.sprintName().isBlank())
                ? request.sprintName().trim()
                : record.getProjectName() + " — Sprint 1";
        String sprintGoal = (request.sprintGoal() != null && !request.sprintGoal().isBlank())
                ? request.sprintGoal().trim()
                : String.format("Deliver %d approved backlog tasks for %s using weighted skill/capacity allocation.",
                        outcome.allocations().size(), record.getProjectName());

        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        sprint.setName(sprintName);
        sprint.setGoal(sprintGoal);
        sprint.setDurationWeeks(durationWeeks);
        sprint.setBufferPercentage(bufferPct);
        sprint.setTotalTeamCapacity(totalCap);
        sprint.setEffectiveCapacity(effectiveCap);
        sprint.setStatus("ACTIVE");
        sprint.setStartDate(LocalDate.now());
        sprint.setTargetEndDate(LocalDate.now().plusWeeks(durationWeeks));
        sprint.setAiProviderUsed("weighted-allocator");
        sprint.setAiModelUsed(String.format("weights(skill=%.0f,cap=%.0f,exp=%.0f,bal=%.0f)",
                outcome.weightsUsed().skillWeight() * 100,
                outcome.weightsUsed().capacityWeight() * 100,
                outcome.weightsUsed().experienceWeight() * 100,
                outcome.weightsUsed().balanceWeight() * 100));
        sprint.setSelectedEmployeeIdsJson(toJson(selectedEmployees.stream().map(EmployeeDto::id).toList()));
        sprint.setUnassignedTasksJson(toJson(outcome.unassignedTaskIds()));
        sprint.setRiskFlagsJson(toJson(outcome.riskFlags()));

        Map<String, BacklogItemDto> taskMap = new HashMap<>();
        persistedTasks.forEach(t -> taskMap.put(t.id(), t));

        double allocatedTotal = 0.0;
        int storyPointsTotal = 0;
        List<TaskAllocation> allocEntities = new ArrayList<>();
        for (EmployeeAllocationService.AllocationResult a : outcome.allocations()) {
            BacklogItemDto t = taskMap.get(a.taskId());
            if (t == null) continue;
            TaskAllocation entity = new TaskAllocation();
            entity.setId("ALC-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
            entity.setSprint(sprint);
            entity.setBacklogItemId(t.id());
            entity.setAssignedEmployeeId(a.employeeId());
            entity.setEstimatedHours(a.estimatedHours());
            entity.setStoryPoints(t.storyPoints());
            entity.setAllocationReason(a.reason());
            entity.setSkillMatchScore(a.skillMatchScore());
            entity.setAllocationScore(a.allocationScore());
            entity.setScoreBreakdownJson(toJson(a.scoreBreakdown()));
            entity.setStatus("TODO");
            entity.setBlocked(false);
            entity.setDelayed(false);
            entity.setManuallyOverridden(false);
            allocEntities.add(entity);
            allocatedTotal += a.estimatedHours();
            storyPointsTotal += t.storyPoints();
        }

        sprint.setTotalAllocatedHours(Math.round(allocatedTotal * 10.0) / 10.0);
        sprint.setTotalStoryPoints(storyPointsTotal);
        sprint.setAiSummary(String.format(
                "Allocated %d of %d approved tasks (%.1f/%.1fh effective capacity, %d unassigned).",
                allocEntities.size(), persistedTasks.size(), allocatedTotal, effectiveCap, outcome.unassignedTaskIds().size()));
        sprint.setRawPrompt("Approved abstract tasks from " + record.getId() + " (" + record.getProjectName() + ")");
        sprint.setRawAiResponse(toJson(Map.of(
                "weightsUsed", outcome.weightsUsed(),
                "allocatedCount", allocEntities.size(),
                "unassignedTaskIds", outcome.unassignedTaskIds(),
                "unassignedReasons", outcome.unassignedReasons(),
                "riskFlags", outcome.riskFlags()
        )));
        sprint.setAllocations(allocEntities);

        Sprint saved = sprintRepository.save(sprint);
        record.setStatus("SPRINT_GENERATED");
        abstractRepository.save(record);

        return sprintService.toDto(saved);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
