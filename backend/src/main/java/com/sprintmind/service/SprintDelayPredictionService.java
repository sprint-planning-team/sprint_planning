package com.sprintmind.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.dto.EmployeeDto;
import com.sprintmind.dto.SprintDelayPredictionDto;
import com.sprintmind.entity.BacklogItem;
import com.sprintmind.entity.Sprint;
import com.sprintmind.entity.SprintPredictionRecord;
import com.sprintmind.entity.TaskAllocation;
import com.sprintmind.repository.BacklogItemRepository;
import com.sprintmind.repository.SprintPredictionRepository;
import com.sprintmind.repository.SprintRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Transparent, explainable Rule-Based Sprint Delay Prediction Baseline.
 * Designed so a trained ML model (using historical records persisted in `sprint_predictions`
 * and completed `sprints`) can be plugged in later without changing API contracts.
 * Explicitly labels output as RULE_BASED_BASELINE (never falsely claims to be a trained ML model).
 */
@Service
public class SprintDelayPredictionService {

    public static final String MODEL_TYPE = "RULE_BASED_BASELINE";
    public static final String DISCLAIMER = "Estimated risk produced by a transparent rule-based baseline model using current sprint metrics. Not a statistically trained ML model yet; historical predictions and outcomes are persisted to support future ML training.";

    private final SprintService sprintService;
    private final SprintRepository sprintRepository;
    private final SprintPredictionRepository predictionRepository;
    private final EmployeeService employeeService;
    private final BacklogItemRepository backlogItemRepository;
    private final BacklogService backlogService;
    private final ObjectMapper objectMapper;

    public SprintDelayPredictionService(
            SprintService sprintService,
            SprintRepository sprintRepository,
            SprintPredictionRepository predictionRepository,
            EmployeeService employeeService,
            BacklogItemRepository backlogItemRepository,
            BacklogService backlogService,
            ObjectMapper objectMapper
    ) {
        this.sprintService = sprintService;
        this.sprintRepository = sprintRepository;
        this.predictionRepository = predictionRepository;
        this.employeeService = employeeService;
        this.backlogItemRepository = backlogItemRepository;
        this.backlogService = backlogService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SprintDelayPredictionDto predictAndPersist(String sprintId) {
        Sprint sprint = sprintService.getEntity(sprintId);
        SprintDelayPredictionDto dto = computePrediction(sprint);

        SprintPredictionRecord entity = new SprintPredictionRecord();
        entity.setId(dto.id());
        entity.setSprintId(sprintId);
        entity.setDelayProbability(dto.delayProbability());
        entity.setRiskLevel(dto.riskLevel());
        entity.setPredictedStatus(dto.predictedStatus());
        entity.setExpectedCompletionDate(dto.expectedCompletionDate());
        entity.setModelType(MODEL_TYPE);
        entity.setRiskFactorsJson(writeJson(dto.riskFactors()));
        entity.setRecommendationsJson(writeJson(dto.recommendations()));
        entity.setMetricsSnapshotJson(writeJson(dto.metricsSnapshot()));
        entity.setExplanation(dto.explanation());
        predictionRepository.save(entity);

        return dto;
    }

    public List<SprintDelayPredictionDto> getHistory(String sprintId) {
        Sprint sprint = sprintService.getEntity(sprintId);
        return predictionRepository.findBySprintIdOrderByCreatedAtDesc(sprintId).stream()
                .map(r -> new SprintDelayPredictionDto(
                        r.getId(),
                        r.getSprintId(),
                        sprint.getName(),
                        r.getDelayProbability(),
                        r.getRiskLevel(),
                        r.getPredictedStatus(),
                        r.getExpectedCompletionDate(),
                        r.getModelType(),
                        DISCLAIMER,
                        readList(r.getRiskFactorsJson()),
                        readList(r.getRecommendationsJson()),
                        readMap(r.getMetricsSnapshotJson()),
                        r.getExplanation(),
                        r.getCreatedAt()
                )).toList();
    }

    /**
     * Pure deterministic calculation exposed for unit testing.
     */
    public SprintDelayPredictionDto computePrediction(Sprint sprint) {
        List<TaskAllocation> allocs = sprint.getAllocations() != null ? sprint.getAllocations() : List.of();
        Map<String, EmployeeDto> empMap = new HashMap<>();
        employeeService.findAll().forEach(e -> empMap.put(e.id(), e));

        int totalTasks = allocs.size();
        int completedTasks = 0;
        int blockedTasks = 0;
        int delayedTasks = 0;
        double remainingHours = 0.0;
        double totalEstimatedHours = 0.0;
        Map<String, Double> hoursByEmp = new HashMap<>();
        Set<String> sprintTaskIds = new HashSet<>();

        for (TaskAllocation a : allocs) {
            sprintTaskIds.add(a.getBacklogItemId());
            totalEstimatedHours += a.getEstimatedHours();
            if (a.getAssignedEmployeeId() != null) {
                hoursByEmp.merge(a.getAssignedEmployeeId(), a.getEstimatedHours(), Double::sum);
            }
            if ("DONE".equalsIgnoreCase(a.getStatus())) {
                completedTasks++;
            } else {
                remainingHours += a.getEstimatedHours();
            }
            if (a.isBlocked()) blockedTasks++;
            if (a.isDelayed()) delayedTasks++;
        }

        int remainingTasks = totalTasks - completedTasks;
        int overloadedMembers = 0;
        for (Map.Entry<String, Double> entry : hoursByEmp.entrySet()) {
            EmployeeDto emp = empMap.get(entry.getKey());
            if (emp != null && entry.getValue() > emp.maxCapacityHours() + 0.01) {
                overloadedMembers++;
            }
        }

        // Count unresolved external dependencies
        int unresolvedDeps = 0;
        for (TaskAllocation a : allocs) {
            if ("DONE".equalsIgnoreCase(a.getStatus())) continue;
            BacklogItem item = backlogItemRepository.findById(a.getBacklogItemId()).orElse(null);
            if (item == null) continue;
            for (String dep : backlogService.readStringList(item.getDependenciesJson())) {
                if (dep != null && !dep.isBlank() && !sprintTaskIds.contains(dep)) {
                    unresolvedDeps++;
                }
            }
        }

        // Historical sprint completion rate (only if COMPLETED/DELAYED sprints exist)
        List<Sprint> historical = sprintRepository.findAll().stream()
                .filter(s -> !s.getId().equals(sprint.getId()))
                .filter(s -> "COMPLETED".equalsIgnoreCase(s.getStatus()) || "DELAYED".equalsIgnoreCase(s.getStatus()))
                .toList();
        Double historicalAvgCompletion = null;
        if (!historical.isEmpty()) {
            historicalAvgCompletion = historical.stream()
                    .mapToDouble(s -> s.getTotalStoryPoints() > 0
                            ? (double) s.getCompletedStoryPoints() / s.getTotalStoryPoints() * 100.0
                            : 100.0)
                    .average().orElse(100.0);
        }

        // Rule-based scoring (transparent additive points clamped 0..95)
        double probability = 8.0; // baseline uncertainty
        List<String> factors = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();

        double effCap = sprint.getEffectiveCapacity() > 0 ? sprint.getEffectiveCapacity() : Math.max(1.0, sprint.getTotalTeamCapacity() * 0.85);
        double capacityRatio = effCap > 0 ? remainingHours / effCap : 0.0;

        // 1. Remaining workload vs effective capacity (up to +32 pts)
        if (capacityRatio > 1.05) {
            probability += 32;
            factors.add(String.format("Remaining workload (%.1fh) exceeds effective buffered capacity (%.1fh).", remainingHours, effCap));
            recommendations.add("Defer lower-priority tasks to preserve the sprint buffer.");
        } else if (capacityRatio > 0.85) {
            probability += 18;
            factors.add(String.format("High remaining workload ratio (%.0f%% of buffered capacity).", capacityRatio * 100));
            recommendations.add("Monitor daily burndown closely and limit mid-sprint scope additions.");
        }

        // 2. Blocked tasks (up to +26 pts)
        if (blockedTasks > 0) {
            int pts = Math.min(26, blockedTasks * 13);
            probability += pts;
            factors.add(blockedTasks + " blocked task(s) currently halting sprint progress.");
            recommendations.add("Prioritize unblocking dependencies in the next daily stand-up.");
        }

        // 3. Already delayed tasks (up to +22 pts)
        if (delayedTasks > 0) {
            int pts = Math.min(22, delayedTasks * 11);
            probability += pts;
            factors.add(delayedTasks + " task(s) explicitly marked as delayed.");
            recommendations.add("Pair engineers on delayed tasks or re-scope remaining acceptance criteria.");
        }

        // 4. Overloaded employees (up to +20 pts)
        if (overloadedMembers > 0) {
            int pts = Math.min(20, overloadedMembers * 10);
            probability += pts;
            factors.add(overloadedMembers + " overloaded team member(s) exceeding max sprint capacity.");
            recommendations.add("Redistribute pending tasks from overloaded members to teammates with free capacity.");
        }

        // 5. External unresolved dependencies (up to +14 pts)
        if (unresolvedDeps > 0) {
            int pts = Math.min(14, unresolvedDeps * 7);
            probability += pts;
            factors.add(unresolvedDeps + " unresolved upstream dependency link(s) outside this sprint.");
            recommendations.add("Mock external contracts or pull prerequisite tasks into the sprint.");
        }

        // 6. Schedule pacing when start/target dates exist
        LocalDate expectedEnd = null;
        if (sprint.getStartDate() != null && sprint.getTargetEndDate() != null) {
            long totalDays = Math.max(1, ChronoUnit.DAYS.between(sprint.getStartDate(), sprint.getTargetEndDate()));
            long elapsedDays = Math.max(0, ChronoUnit.DAYS.between(sprint.getStartDate(), LocalDate.now()));
            double expectedProgress = Math.min(1.0, (double) elapsedDays / totalDays);
            double actualProgress = totalTasks > 0 ? (double) completedTasks / totalTasks : 0.0;
            if (elapsedDays > 0 && expectedProgress - actualProgress > 0.25) {
                probability += 16;
                factors.add(String.format("Schedule lag: %.0f%% time elapsed vs %.0f%% tasks completed.", expectedProgress * 100, actualProgress * 100));
                recommendations.add("Hold a mid-sprint triage to cut stretch items and protect the Sprint Goal.");
            }
            double dailyBurn = effCap / totalDays;
            long daysNeeded = dailyBurn > 0 ? (long) Math.ceil(remainingHours / dailyBurn) : totalDays;
            expectedEnd = LocalDate.now().plusDays(Math.max(0, daysNeeded));
        } else if (effCap > 0) {
            int estDays = Math.max(1, (int) Math.ceil((remainingHours / Math.max(1.0, effCap)) * (sprint.getDurationWeeks() * 5.0)));
            expectedEnd = LocalDate.now().plusDays(estDays);
        }

        // 7. Historical performance adjustment
        if (historicalAvgCompletion != null && historicalAvgCompletion < 75.0) {
            probability += 12;
            factors.add(String.format("Historical completion rate averages %.0f%% across %d past sprint(s).", historicalAvgCompletion, historical.size()));
            recommendations.add("Reduce committed story points to better match historical velocity.");
        }

        // If sprint is already 100% done
        if (totalTasks > 0 && completedTasks == totalTasks) {
            probability = 2;
            factors.clear();
            recommendations.clear();
            factors.add("All tasks in this sprint are completed.");
            recommendations.add("Proceed to sprint review and mark the sprint as COMPLETED.");
        }

        int finalProb = (int) Math.max(0, Math.min(95, Math.round(probability)));
        String riskLevel = finalProb >= 65 ? "HIGH" : finalProb >= 35 ? "MEDIUM" : "LOW";
        String predictedStatus = "COMPLETED".equalsIgnoreCase(sprint.getStatus()) ? "ON_TRACK"
                : finalProb >= 75 ? "AT_RISK"
                : finalProb >= 40 ? "WATCH"
                : "ON_TRACK";

        if (factors.isEmpty()) {
            factors.add("Balanced workload with no blocked or delayed tasks detected.");
        }
        if (recommendations.isEmpty()) {
            recommendations.add("Maintain current pace and keep daily stand-up checks focused on dependencies.");
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("totalTasks", totalTasks);
        snapshot.put("completedTasks", completedTasks);
        snapshot.put("remainingTasks", remainingTasks);
        snapshot.put("blockedTasks", blockedTasks);
        snapshot.put("delayedTasks", delayedTasks);
        snapshot.put("totalEstimatedHours", round1(totalEstimatedHours));
        snapshot.put("remainingHours", round1(remainingHours));
        snapshot.put("effectiveCapacityHours", round1(effCap));
        snapshot.put("overloadedMembers", overloadedMembers);
        snapshot.put("unresolvedDependencies", unresolvedDeps);
        snapshot.put("historicalSprintsCount", historical.size());
        if (historicalAvgCompletion != null) {
            snapshot.put("historicalAvgCompletionRate", round1(historicalAvgCompletion));
        }

        String explanation = String.format(
                "Rule-based baseline evaluated %d tasks (%d done, %d blocked, %d delayed), %.1f/%.1fh remaining capacity ratio, %d overloaded member(s), and %d unresolved dependency link(s), yielding %d%% delay risk (%s).",
                totalTasks, completedTasks, blockedTasks, delayedTasks, remainingHours, effCap, overloadedMembers, unresolvedDeps, finalProb, riskLevel);

        return new SprintDelayPredictionDto(
                "PRD-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                sprint.getId(),
                sprint.getName(),
                finalProb,
                riskLevel,
                predictedStatus,
                expectedEnd,
                MODEL_TYPE,
                DISCLAIMER,
                factors,
                recommendations,
                snapshot,
                explanation,
                java.time.Instant.now()
        );
    }

    private double round1(double v) { return Math.round(v * 10.0) / 10.0; }

    private String writeJson(Object obj) {
        try { return objectMapper.writeValueAsString(obj); } catch (Exception e) { return "[]"; }
    }

    private List<String> readList(String json) {
        try { return objectMapper.readValue(json, new TypeReference<List<String>>() {}); } catch (Exception e) { return List.of(); }
    }

    private Map<String, Object> readMap(String json) {
        try { return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {}); } catch (Exception e) { return Map.of(); }
    }
}
