package com.sprintmind.service;

import com.sprintmind.dto.AnalyticsDtos.*;
import com.sprintmind.dto.EmployeeDto;
import com.sprintmind.entity.BacklogItem;
import com.sprintmind.entity.Sprint;
import com.sprintmind.entity.SprintPredictionRecord;
import com.sprintmind.entity.TaskAllocation;
import com.sprintmind.repository.BacklogItemRepository;
import com.sprintmind.repository.SprintPredictionRepository;
import com.sprintmind.repository.SprintRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Real database-backed Sprint Analytics Service.
 * Never fabricates historical metrics or actual hours — returns null/empty flags when absent.
 */
@Service
public class SprintAnalyticsService {

    private final SprintRepository sprintRepository;
    private final BacklogItemRepository backlogItemRepository;
    private final SprintPredictionRepository predictionRepository;
    private final EmployeeService employeeService;

    public SprintAnalyticsService(
            SprintRepository sprintRepository,
            BacklogItemRepository backlogItemRepository,
            SprintPredictionRepository predictionRepository,
            EmployeeService employeeService
    ) {
        this.sprintRepository = sprintRepository;
        this.backlogItemRepository = backlogItemRepository;
        this.predictionRepository = predictionRepository;
        this.employeeService = employeeService;
    }

    public OverviewMetrics getOverview(LocalDate from, LocalDate to, String sprintId) {
        List<Sprint> sprints = filterSprints(from, to, sprintId);
        List<BacklogItem> allBacklog = backlogItemRepository.findAll();
        Map<String, SprintPredictionRecord> latestPreds = latestPredictionsBySprint();

        int totalSprints = sprints.size();
        int completedSprints = 0;
        int activeSprints = 0;
        int delayedSprints = 0;
        double sumCompletion = 0.0;
        int totalTasks = 0;
        int completedTasks = 0;
        int blockedTasks = 0;
        double estSum = 0.0;
        double actSum = 0.0;
        int actualCount = 0;

        List<SprintTrendPoint> trends = new ArrayList<>();
        for (Sprint s : sprints) {
            String st = s.getStatus() != null ? s.getStatus().toUpperCase(Locale.ROOT) : "ACTIVE";
            if ("COMPLETED".equals(st)) completedSprints++;
            else if ("DELAYED".equals(st)) delayedSprints++;
            else activeSprints++;

            int donePts = 0;
            int sprintTasks = s.getAllocations().size();
            int sprintDone = 0;
            for (TaskAllocation a : s.getAllocations()) {
                totalTasks++;
                if ("DONE".equalsIgnoreCase(a.getStatus())) {
                    completedTasks++;
                    sprintDone++;
                    donePts += a.getStoryPoints();
                }
                if (a.isBlocked()) blockedTasks++;
                if (a.getActualHours() != null && a.getActualHours() > 0) {
                    estSum += a.getEstimatedHours();
                    actSum += a.getActualHours();
                    actualCount++;
                }
            }
            int completedPts = s.getCompletedStoryPoints() > 0 ? s.getCompletedStoryPoints() : donePts;
            double rate = s.getTotalStoryPoints() > 0
                    ? round1((double) completedPts / s.getTotalStoryPoints() * 100.0)
                    : (sprintTasks > 0 ? round1((double) sprintDone / sprintTasks * 100.0) : 0.0);
            sumCompletion += rate;

            SprintPredictionRecord pred = latestPreds.get(s.getId());
            trends.add(new SprintTrendPoint(
                    s.getId(),
                    s.getName(),
                    s.getTotalStoryPoints(),
                    completedPts,
                    rate,
                    pred != null ? pred.getDelayProbability() : null,
                    st
            ));
        }

        Collections.reverse(trends); // chronological left-to-right

        Map<String, Long> byComplexity = initCountMap("LOW", "MEDIUM", "HIGH");
        Map<String, Long> byPriority = initCountMap("High", "Medium", "Low");
        Map<String, Long> byStatus = initCountMap("READY", "PLANNED", "IN_PROGRESS", "DONE");
        for (BacklogItem b : allBacklog) {
            String c = b.getComplexity() != null ? b.getComplexity().toUpperCase(Locale.ROOT) : "MEDIUM";
            byComplexity.merge(c, 1L, Long::sum);
            byPriority.merge(b.getPriority() != null ? b.getPriority() : "Medium", 1L, Long::sum);
            byStatus.merge(b.getStatus() != null ? b.getStatus().toUpperCase(Locale.ROOT) : "READY", 1L, Long::sum);
        }

        Double avgCompletion = totalSprints > 0 ? round1(sumCompletion / totalSprints) : null;
        Double estVsActRatio = (actualCount > 0 && estSum > 0) ? round2(actSum / estSum) : null;

        return new OverviewMetrics(
                totalSprints,
                completedSprints,
                activeSprints,
                delayedSprints,
                avgCompletion,
                totalTasks,
                completedTasks,
                blockedTasks,
                estVsActRatio,
                actualCount > 0,
                completedSprints > 0 || delayedSprints > 0,
                trends,
                byComplexity,
                byPriority,
                byStatus
        );
    }

    public List<EmployeeMetric> getEmployeeMetrics(LocalDate from, LocalDate to, String sprintId) {
        List<Sprint> sprints = filterSprints(from, to, sprintId);
        List<EmployeeDto> employees = employeeService.findAll();

        Map<String, Double> allocHrs = new HashMap<>();
        Map<String, Double> actHrs = new HashMap<>();
        Map<String, Boolean> hasAct = new HashMap<>();
        Map<String, Integer> assigned = new HashMap<>();
        Map<String, Integer> completed = new HashMap<>();
        Map<String, Integer> blocked = new HashMap<>();

        for (Sprint s : sprints) {
            for (TaskAllocation a : s.getAllocations()) {
                String empId = a.getAssignedEmployeeId();
                if (empId == null) continue;
                allocHrs.merge(empId, a.getEstimatedHours(), Double::sum);
                assigned.merge(empId, 1, Integer::sum);
                if ("DONE".equalsIgnoreCase(a.getStatus())) completed.merge(empId, 1, Integer::sum);
                if (a.isBlocked()) blocked.merge(empId, 1, Integer::sum);
                if (a.getActualHours() != null && a.getActualHours() > 0) {
                    actHrs.merge(empId, a.getActualHours(), Double::sum);
                    hasAct.put(empId, true);
                }
            }
        }

        int sprintCount = Math.max(1, sprints.size());
        return employees.stream().map(emp -> {
            double allocated = round1(allocHrs.getOrDefault(emp.id(), 0.0));
            double totalCap = emp.maxCapacityHours() * sprintCount;
            int util = totalCap > 0 ? (int) Math.round((allocated / totalCap) * 100.0) : 0;
            int tot = assigned.getOrDefault(emp.id(), 0);
            int done = completed.getOrDefault(emp.id(), 0);
            return new EmployeeMetric(
                    emp.id(),
                    emp.name(),
                    emp.role(),
                    emp.experienceLevel(),
                    emp.avatarColor(),
                    emp.maxCapacityHours(),
                    allocated,
                    hasAct.getOrDefault(emp.id(), false) ? round1(actHrs.get(emp.id())) : null,
                    util,
                    tot,
                    done,
                    tot - done,
                    blocked.getOrDefault(emp.id(), 0)
            );
        }).toList();
    }

    public List<SprintMetric> getSprintMetrics(LocalDate from, LocalDate to, String sprintId) {
        List<Sprint> sprints = filterSprints(from, to, sprintId);
        Map<String, SprintPredictionRecord> latestPreds = latestPredictionsBySprint();

        return sprints.stream().map(s -> {
            int donePts = 0;
            int doneTasks = 0;
            int blockedTasks = 0;
            double actTotal = 0.0;
            boolean hasAct = false;
            for (TaskAllocation a : s.getAllocations()) {
                if ("DONE".equalsIgnoreCase(a.getStatus())) {
                    doneTasks++;
                    donePts += a.getStoryPoints();
                }
                if (a.isBlocked()) blockedTasks++;
                if (a.getActualHours() != null && a.getActualHours() > 0) {
                    actTotal += a.getActualHours();
                    hasAct = true;
                }
            }
            int completedPts = s.getCompletedStoryPoints() > 0 ? s.getCompletedStoryPoints() : donePts;
            double rate = s.getTotalStoryPoints() > 0
                    ? round1((double) completedPts / s.getTotalStoryPoints() * 100.0)
                    : (s.getAllocations().isEmpty() ? 0.0 : round1((double) doneTasks / s.getAllocations().size() * 100.0));
            SprintPredictionRecord pred = latestPreds.get(s.getId());

            return new SprintMetric(
                    s.getId(),
                    s.getName(),
                    s.getStatus() != null ? s.getStatus() : "ACTIVE",
                    s.getStartDate(),
                    s.getTargetEndDate(),
                    s.getActualEndDate(),
                    s.getTotalStoryPoints(),
                    completedPts,
                    rate,
                    s.getTotalAllocatedHours(),
                    s.getEffectiveCapacity(),
                    hasAct ? Double.valueOf(round1(actTotal)) : s.getActualHoursTotal(),
                    pred != null ? pred.getDelayProbability() : null,
                    pred != null ? pred.getRiskLevel() : null,
                    s.getAllocations().size(),
                    doneTasks,
                    blockedTasks
            );
        }).toList();
    }

    public TaskMetricSummary getTaskMetrics() {
        List<BacklogItem> items = backlogItemRepository.findAll();
        Map<String, Long> byComplexity = initCountMap("LOW", "MEDIUM", "HIGH");
        Map<String, Long> byPriority = initCountMap("High", "Medium", "Low");
        Map<String, Long> byStatus = initCountMap("READY", "PLANNED", "IN_PROGRESS", "DONE");

        double estSum = 0.0;
        double actSum = 0.0;
        int actCount = 0;
        List<TaskVarianceRow> varianceRows = new ArrayList<>();

        for (BacklogItem b : items) {
            byComplexity.merge(b.getComplexity() != null ? b.getComplexity().toUpperCase(Locale.ROOT) : "MEDIUM", 1L, Long::sum);
            byPriority.merge(b.getPriority() != null ? b.getPriority() : "Medium", 1L, Long::sum);
            byStatus.merge(b.getStatus() != null ? b.getStatus().toUpperCase(Locale.ROOT) : "READY", 1L, Long::sum);
            estSum += b.getEstimatedHours();
            if (b.getActualHours() != null && b.getActualHours() > 0) {
                actSum += b.getActualHours();
                actCount++;
                varianceRows.add(new TaskVarianceRow(
                        b.getId(),
                        b.getTitle(),
                        b.getComplexity() != null ? b.getComplexity() : "MEDIUM",
                        b.getEstimatedHours(),
                        b.getActualHours(),
                        round1(b.getActualHours() - b.getEstimatedHours())
                ));
            }
        }

        return new TaskMetricSummary(
                items.size(),
                byComplexity,
                byPriority,
                byStatus,
                items.isEmpty() ? null : round1(estSum / items.size()),
                actCount == 0 ? null : round1(actSum / actCount),
                actCount,
                varianceRows
        );
    }

    private List<Sprint> filterSprints(LocalDate from, LocalDate to, String sprintId) {
        return sprintRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(s -> sprintId == null || sprintId.isBlank() || s.getId().equals(sprintId))
                .filter(s -> {
                    if (from == null && to == null) return true;
                    Instant created = s.getCreatedAt();
                    LocalDate date = s.getStartDate() != null ? s.getStartDate()
                            : (created != null ? created.atZone(ZoneOffset.UTC).toLocalDate() : LocalDate.now());
                    if (from != null && date.isBefore(from)) return false;
                    if (to != null && date.isAfter(to)) return false;
                    return true;
                })
                .toList();
    }

    private Map<String, SprintPredictionRecord> latestPredictionsBySprint() {
        Map<String, SprintPredictionRecord> map = new HashMap<>();
        for (SprintPredictionRecord p : predictionRepository.findAllByOrderByCreatedAtDesc()) {
            map.putIfAbsent(p.getSprintId(), p);
        }
        return map;
    }

    private Map<String, Long> initCountMap(String... keys) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (String k : keys) m.put(k, 0L);
        return m;
    }

    private double round1(double v) { return Math.round(v * 10.0) / 10.0; }
    private double round2(double v) { return Math.round(v * 100.0) / 100.0; }
}
