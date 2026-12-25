package com.sprintmind.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.config.AiProperties;
import com.sprintmind.dto.*;
import com.sprintmind.entity.BacklogItem;
import com.sprintmind.entity.Sprint;
import com.sprintmind.entity.TaskAllocation;
import com.sprintmind.exception.ResourceNotFoundException;
import com.sprintmind.repository.BacklogItemRepository;
import com.sprintmind.repository.SprintRepository;
import com.sprintmind.repository.TaskAllocationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class SprintService {

    private final SprintRepository sprintRepository;
    private final TaskAllocationRepository allocationRepository;
    private final BacklogItemRepository backlogItemRepository;
    private final EmployeeService employeeService;
    private final BacklogService backlogService;
    private final AiSprintPlannerService aiPlannerService;
    private final EmployeeAllocationService allocationService;
    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;

    public SprintService(
            SprintRepository sprintRepository,
            TaskAllocationRepository allocationRepository,
            BacklogItemRepository backlogItemRepository,
            EmployeeService employeeService,
            BacklogService backlogService,
            AiSprintPlannerService aiPlannerService,
            EmployeeAllocationService allocationService,
            AiProperties aiProperties,
            ObjectMapper objectMapper
    ) {
        this.sprintRepository = sprintRepository;
        this.allocationRepository = allocationRepository;
        this.backlogItemRepository = backlogItemRepository;
        this.employeeService = employeeService;
        this.backlogService = backlogService;
        this.aiPlannerService = aiPlannerService;
        this.allocationService = allocationService;
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
    }

    public List<SprintResponseDto> findAll() {
        return sprintRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toDto)
                .toList();
    }

    public SprintResponseDto findById(String id) {
        return toDto(getEntity(id));
    }

    public Sprint getEntity(String id) {
        return sprintRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sprint not found: " + id));
    }

    @Transactional
    public SprintResponseDto generateSprint(SprintGenerateRequest request) {
        List<EmployeeDto> allEmployees = employeeService.findAll();
        List<EmployeeDto> selectedEmployees = (request.employeeIds() == null || request.employeeIds().isEmpty())
                ? allEmployees
                : allEmployees.stream().filter(e -> request.employeeIds().contains(e.id())).toList();

        if (selectedEmployees.isEmpty()) {
            throw new IllegalArgumentException("At least one team member must be selected to generate a sprint.");
        }

        List<BacklogItemDto> allBacklog = backlogService.findAll();
        List<BacklogItemDto> selectedTasks = (request.backlogItemIds() == null || request.backlogItemIds().isEmpty())
                ? allBacklog
                : allBacklog.stream().filter(t -> request.backlogItemIds().contains(t.id())).toList();

        if (selectedTasks.isEmpty()) {
            throw new IllegalArgumentException("At least one backlog item must be selected to generate a sprint.");
        }

        int durationWeeks = request.durationWeeks() != null ? request.durationWeeks() : 2;
        double bufferPct = request.bufferPercentage() != null ? request.bufferPercentage() : aiProperties.getBufferPercentage();
        AllocationWeights weights = allocationService.resolveWeights(request.weights());

        AiSprintPlannerService.GenerationResult gen = aiPlannerService.generatePlan(
                selectedEmployees,
                selectedTasks,
                durationWeeks,
                bufferPct,
                request.sprintName(),
                request.sprintGoal(),
                request.preferredProvider()
        );

        AiSprintPlanResponse plan = gen.plan();
        double totalTeamCap = selectedEmployees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectiveCap = Math.round(totalTeamCap * (1.0 - bufferPct / 100.0) * 10.0) / 10.0;

        long sprintNumber = sprintRepository.count() + 1;
        String sprintId = "SPR-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String sprintName = (request.sprintName() != null && !request.sprintName().isBlank())
                ? request.sprintName().trim()
                : (plan.sprintName() != null && !plan.sprintName().isBlank()
                        ? plan.sprintName()
                        : "Sprint " + sprintNumber + " (" + durationWeeks + "w)");

        Sprint sprint = new Sprint();
        sprint.setId(sprintId);
        sprint.setName(sprintName);
        sprint.setGoal(plan.sprintGoal());
        sprint.setDurationWeeks(durationWeeks);
        sprint.setBufferPercentage(bufferPct);
        sprint.setTotalTeamCapacity(totalTeamCap);
        sprint.setEffectiveCapacity(effectiveCap);
        sprint.setStatus("ACTIVE");
        sprint.setStartDate(LocalDate.now());
        sprint.setTargetEndDate(LocalDate.now().plusWeeks(durationWeeks));
        sprint.setAiProviderUsed(gen.providerUsed());
        sprint.setAiModelUsed(gen.modelUsed());
        sprint.setAiSummary(gen.summary());
        sprint.setRawPrompt(gen.promptSent());
        sprint.setRawAiResponse(gen.rawResponse());
        sprint.setSelectedEmployeeIdsJson(writeJson(selectedEmployees.stream().map(EmployeeDto::id).toList()));

        Map<String, BacklogItemDto> taskMap = new HashMap<>();
        selectedTasks.forEach(t -> taskMap.put(t.id(), t));
        Map<String, EmployeeDto> empMap = new HashMap<>();
        selectedEmployees.forEach(e -> empMap.put(e.id(), e));

        double totalAllocatedHours = 0.0;
        int totalStoryPoints = 0;
        Map<String, Double> usedByEmp = new HashMap<>();
        List<TaskAllocation> allocEntities = new ArrayList<>();

        for (AiSprintPlanResponse.PlannedAllocation pa : plan.allocations()) {
            BacklogItemDto task = taskMap.get(pa.taskId());
            EmployeeDto emp = empMap.get(pa.assignedEmployeeId());
            if (task == null || emp == null) continue;

            double avgUtil = selectedEmployees.stream()
                    .mapToDouble(e -> e.maxCapacityHours() > 0 ? usedByEmp.getOrDefault(e.id(), 0.0) / e.maxCapacityHours() : 1.0)
                    .average().orElse(0.0);
            EmployeeAllocationService.CandidateScore score = allocationService.scoreCandidate(
                    emp, task, usedByEmp.getOrDefault(emp.id(), 0.0), avgUtil, weights);

            TaskAllocation alloc = new TaskAllocation();
            alloc.setId("ALC-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
            alloc.setSprint(sprint);
            alloc.setBacklogItemId(task.id());
            alloc.setAssignedEmployeeId(emp.id());
            alloc.setEstimatedHours(pa.estimatedHours() > 0 ? pa.estimatedHours() : task.estimatedHours());
            alloc.setStoryPoints(task.storyPoints());
            alloc.setAllocationReason(pa.allocationReason());
            alloc.setSkillMatchScore(score.skillMatchScore());
            alloc.setAllocationScore(score.totalWeightedScore());
            alloc.setScoreBreakdownJson(writeJson(score.breakdown()));
            alloc.setStatus("TODO");
            alloc.setBlocked(false);
            alloc.setDelayed(false);
            alloc.setManuallyOverridden(false);
            allocEntities.add(alloc);

            usedByEmp.merge(emp.id(), alloc.getEstimatedHours(), Double::sum);
            totalAllocatedHours += alloc.getEstimatedHours();
            totalStoryPoints += alloc.getStoryPoints();

            backlogItemRepository.findById(task.id()).ifPresent(item -> {
                if ("READY".equalsIgnoreCase(item.getStatus())) {
                    item.setStatus("PLANNED");
                    backlogItemRepository.save(item);
                }
            });
        }

        List<String> unassignedIds = plan.unassignedTasks().stream()
                .map(AiSprintPlanResponse.UnassignedTask::taskId)
                .toList();

        sprint.setTotalAllocatedHours(Math.round(totalAllocatedHours * 10.0) / 10.0);
        sprint.setTotalStoryPoints(totalStoryPoints);
        sprint.setUnassignedTasksJson(writeJson(unassignedIds));
        sprint.setRiskFlagsJson(writeJson(gen.riskFlags()));
        sprint.setAllocations(allocEntities);

        Sprint saved = sprintRepository.save(sprint);
        return toDto(saved);
    }

    @Transactional
    public SprintResponseDto reassignTask(String sprintId, String allocationId, ReassignRequest request) {
        Sprint sprint = getEntity(sprintId);
        EmployeeDto targetEmployee = employeeService.findById(request.employeeId());

        TaskAllocation target = sprint.getAllocations().stream()
                .filter(a -> a.getId().equals(allocationId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Allocation not found: " + allocationId));

        String previousEmpId = target.getAssignedEmployeeId();
        target.setPreviousEmployeeId(previousEmpId);
        target.setAssignedEmployeeId(targetEmployee.id());
        target.setManuallyOverridden(true);

        BacklogItem item = backlogItemRepository.findById(target.getBacklogItemId()).orElse(null);
        if (item != null) {
            BacklogItemDto taskDto = backlogService.toDto(item);
            double currentlyAllocated = sprint.getAllocations().stream()
                    .filter(a -> !a.getId().equals(target.getId()) && targetEmployee.id().equals(a.getAssignedEmployeeId()))
                    .mapToDouble(TaskAllocation::getEstimatedHours).sum();
            EmployeeAllocationService.CandidateScore cs = allocationService.scoreCandidate(
                    targetEmployee, taskDto, currentlyAllocated, 0.5, allocationService.getDefaultWeights());
            target.setSkillMatchScore(cs.skillMatchScore());
            target.setAllocationScore(cs.totalWeightedScore());
            target.setScoreBreakdownJson(writeJson(cs.breakdown()));
        }

        String reasonNote = (request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : String.format("Manually reassigned to %s (%s %s) · score %.1f/100 (%d%% skill match).",
                        targetEmployee.name(), targetEmployee.experienceLevel(), targetEmployee.role(),
                        target.getAllocationScore(), target.getSkillMatchScore());
        target.setAllocationReason(reasonNote);

        allocationRepository.save(target);
        recomputeRiskFlags(sprint);
        Sprint updated = sprintRepository.save(sprint);
        return toDto(updated);
    }

    @Transactional
    public SprintResponseDto updateAllocationStatus(String sprintId, String allocationId, String status) {
        return updateAllocationTracking(sprintId, allocationId, status, null, null, null);
    }

    @Transactional
    public SprintResponseDto updateAllocationTracking(
            String sprintId,
            String allocationId,
            String status,
            Double actualHours,
            Boolean blocked,
            Boolean delayed
    ) {
        Sprint sprint = getEntity(sprintId);
        TaskAllocation target = sprint.getAllocations().stream()
                .filter(a -> a.getId().equals(allocationId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Allocation not found: " + allocationId));

        if (status != null && !status.isBlank()) {
            String normalized = switch (status.trim().toUpperCase(Locale.ROOT)) {
                case "IN_PROGRESS", "REVIEW", "DONE" -> status.trim().toUpperCase(Locale.ROOT);
                default -> "TODO";
            };
            target.setStatus(normalized);
        }
        if (actualHours != null && actualHours >= 0) {
            target.setActualHours(actualHours);
            backlogItemRepository.findById(target.getBacklogItemId()).ifPresent(item -> {
                item.setActualHours(actualHours);
                if ("DONE".equalsIgnoreCase(target.getStatus())) {
                    item.setStatus("DONE");
                }
                backlogItemRepository.save(item);
            });
        }
        if (blocked != null) target.setBlocked(blocked);
        if (delayed != null) target.setDelayed(delayed);
        allocationRepository.save(target);

        // Sync completed story points & actual hours total on Sprint
        int completedPts = 0;
        double actualTotal = 0.0;
        boolean anyActual = false;
        for (TaskAllocation a : sprint.getAllocations()) {
            if ("DONE".equalsIgnoreCase(a.getStatus())) completedPts += a.getStoryPoints();
            if (a.getActualHours() != null && a.getActualHours() > 0) {
                actualTotal += a.getActualHours();
                anyActual = true;
            }
        }
        sprint.setCompletedStoryPoints(completedPts);
        sprint.setActualHoursTotal(anyActual ? Math.round(actualTotal * 10.0) / 10.0 : null);
        recomputeRiskFlags(sprint);
        sprintRepository.save(sprint);
        return toDto(sprint);
    }

    @Transactional
    public SprintResponseDto updateSprintStatus(String sprintId, String status, LocalDate actualEndDate) {
        Sprint sprint = getEntity(sprintId);
        String normalized = switch (status == null ? "ACTIVE" : status.trim().toUpperCase(Locale.ROOT)) {
            case "PLANNED", "COMPLETED", "DELAYED" -> status.trim().toUpperCase(Locale.ROOT);
            default -> "ACTIVE";
        };
        sprint.setStatus(normalized);
        if ("COMPLETED".equals(normalized)) {
            sprint.setActualEndDate(actualEndDate != null ? actualEndDate : LocalDate.now());
        } else if (actualEndDate != null) {
            sprint.setActualEndDate(actualEndDate);
        }
        return toDto(sprintRepository.save(sprint));
    }

    @Transactional
    public void deleteSprint(String id) {
        if (!sprintRepository.existsById(id)) {
            throw new ResourceNotFoundException("Sprint not found: " + id);
        }
        sprintRepository.deleteById(id);
    }

    private void recomputeRiskFlags(Sprint sprint) {
        List<String> selectedEmpIds = readList(sprint.getSelectedEmployeeIdsJson(), new TypeReference<List<String>>() {});
        Map<String, EmployeeDto> empMap = new HashMap<>();
        for (EmployeeDto e : employeeService.findAll()) {
            if (selectedEmpIds.isEmpty() || selectedEmpIds.contains(e.id())) {
                empMap.put(e.id(), e);
            }
        }

        Map<String, Double> used = new HashMap<>();
        Set<String> assignedTaskIds = new HashSet<>();
        for (TaskAllocation a : sprint.getAllocations()) {
            if (a.getAssignedEmployeeId() != null) {
                used.merge(a.getAssignedEmployeeId(), a.getEstimatedHours(), Double::sum);
            }
            assignedTaskIds.add(a.getBacklogItemId());
        }

        List<RiskFlagDto> flags = new ArrayList<>();
        for (EmployeeDto emp : empMap.values()) {
            double hrs = used.getOrDefault(emp.id(), 0.0);
            if (hrs > emp.maxCapacityHours() + 0.01) {
                flags.add(new RiskFlagDto(
                        "OVERLOADED_MEMBER",
                        "HIGH",
                        emp.name() + " is Overloaded",
                        String.format("Allocated %.1f / %.1f hrs (%.0f%%) after update.",
                                hrs, emp.maxCapacityHours(), emp.maxCapacityHours() > 0 ? hrs / emp.maxCapacityHours() * 100 : 100),
                        emp.id()
                ));
            }
        }

        for (TaskAllocation a : sprint.getAllocations()) {
            if (a.isBlocked()) {
                flags.add(new RiskFlagDto("BLOCKED_TASK", "HIGH",
                        "Blocked: " + a.getBacklogItemId(),
                        "Task is currently flagged as blocked and may delay sprint completion.",
                        a.getBacklogItemId()));
            }
            if (a.isDelayed()) {
                flags.add(new RiskFlagDto("DELAYED_TASK", "HIGH",
                        "Delayed: " + a.getBacklogItemId(),
                        "Task is explicitly marked as delayed.",
                        a.getBacklogItemId()));
            }
        }

        List<String> unassignedIds = readList(sprint.getUnassignedTasksJson(), new TypeReference<List<String>>() {});
        for (String taskId : unassignedIds) {
            BacklogItem item = backlogItemRepository.findById(taskId).orElse(null);
            flags.add(new RiskFlagDto(
                    "UNASSIGNED_TASK",
                    (item != null && "High".equalsIgnoreCase(item.getPriority())) ? "HIGH" : "MEDIUM",
                    "Unassigned: " + (item != null ? item.getTitle() : taskId),
                    "Task was deferred from this sprint plan to respect capacity constraints.",
                    taskId
            ));
        }

        for (TaskAllocation a : sprint.getAllocations()) {
            BacklogItem item = backlogItemRepository.findById(a.getBacklogItemId()).orElse(null);
            if (item == null) continue;
            for (String dep : backlogService.readStringList(item.getDependenciesJson())) {
                if (!dep.isBlank() && !assignedTaskIds.contains(dep)) {
                    flags.add(new RiskFlagDto(
                            "DEPENDENCY_RISK",
                            "HIGH",
                            "Dependency Risk: " + item.getId() + " needs " + dep,
                            String.format("Task %s depends on %s, which is not scheduled in this sprint.", item.getId(), dep),
                            item.getId()
                    ));
                }
            }
        }

        sprint.setRiskFlagsJson(writeJson(flags));
    }

    public SprintResponseDto toDto(Sprint sprint) {
        Map<String, EmployeeDto> allEmpMap = new HashMap<>();
        employeeService.findAll().forEach(e -> allEmpMap.put(e.id(), e));
        Map<String, BacklogItemDto> allTaskMap = new HashMap<>();
        backlogService.findAll().forEach(t -> allTaskMap.put(t.id(), t));

        List<String> selectedEmpIds = readList(sprint.getSelectedEmployeeIdsJson(), new TypeReference<List<String>>() {});
        List<EmployeeDto> teamMembers = selectedEmpIds.isEmpty()
                ? new ArrayList<>(allEmpMap.values())
                : selectedEmpIds.stream().map(allEmpMap::get).filter(Objects::nonNull).toList();

        List<TaskAllocationDto> allocDtos = sprint.getAllocations().stream().map(a -> {
            EmployeeDto emp = a.getAssignedEmployeeId() != null ? allEmpMap.get(a.getAssignedEmployeeId()) : null;
            BacklogItemDto task = allTaskMap.get(a.getBacklogItemId());
            return new TaskAllocationDto(
                    a.getId(),
                    sprint.getId(),
                    a.getBacklogItemId(),
                    task != null ? task.title() : a.getBacklogItemId(),
                    task != null ? task.description() : "",
                    task != null ? task.priority() : "Medium",
                    task != null && task.complexity() != null ? task.complexity() : "MEDIUM",
                    task != null ? task.requiredSkills() : List.of(),
                    task != null ? task.dependencies() : List.of(),
                    a.getAssignedEmployeeId(),
                    emp != null ? emp.name() : "Unassigned",
                    emp != null ? emp.role() : "",
                    emp != null ? emp.avatarColor() : "#64748b",
                    a.getEstimatedHours(),
                    a.getActualHours(),
                    a.getStoryPoints(),
                    a.getAllocationReason(),
                    a.getSkillMatchScore(),
                    a.getAllocationScore(),
                    readMap(a.getScoreBreakdownJson()),
                    a.getStatus(),
                    a.isBlocked(),
                    a.isDelayed(),
                    a.isManuallyOverridden(),
                    a.getPreviousEmployeeId()
            );
        }).toList();

        List<String> unassignedIds = readList(sprint.getUnassignedTasksJson(), new TypeReference<List<String>>() {});
        List<BacklogItemDto> unassignedTasks = unassignedIds.stream()
                .map(allTaskMap::get)
                .filter(Objects::nonNull)
                .toList();

        List<RiskFlagDto> riskFlags = readList(sprint.getRiskFlagsJson(), new TypeReference<List<RiskFlagDto>>() {});

        return new SprintResponseDto(
                sprint.getId(),
                sprint.getName(),
                sprint.getGoal(),
                sprint.getDurationWeeks(),
                sprint.getBufferPercentage(),
                sprint.getTotalTeamCapacity(),
                sprint.getEffectiveCapacity(),
                sprint.getTotalAllocatedHours(),
                sprint.getTotalStoryPoints(),
                sprint.getCompletedStoryPoints(),
                sprint.getActualHoursTotal(),
                sprint.getStatus() != null ? sprint.getStatus() : "ACTIVE",
                sprint.getStartDate(),
                sprint.getTargetEndDate(),
                sprint.getActualEndDate(),
                sprint.getAiProviderUsed(),
                sprint.getAiModelUsed(),
                sprint.getAiSummary(),
                allocDtos,
                unassignedIds,
                unassignedTasks,
                riskFlags,
                teamMembers,
                sprint.getRawPrompt(),
                sprint.getRawAiResponse(),
                sprint.getCreatedAt()
        );
    }

    private <T> List<T> readList(String json, TypeReference<List<T>> typeRef) {
        if (json == null || json.isBlank()) return List.of();
        try { return objectMapper.readValue(json, typeRef); } catch (Exception e) { return List.of(); }
    }

    private Map<String, Double> readMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try { return objectMapper.readValue(json, new TypeReference<Map<String, Double>>() {}); } catch (Exception e) { return Map.of(); }
    }

    private String writeJson(Object obj) {
        try { return objectMapper.writeValueAsString(obj); } catch (Exception e) { return "[]"; }
    }
}
