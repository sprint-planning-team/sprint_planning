package com.sprintmind.service;

import com.sprintmind.config.AllocationProperties;
import com.sprintmind.dto.*;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Intelligent Weighted Employee Allocation Engine.
 * Default configurable weights:
 *   - Skill match: 40%
 *   - Available capacity: 30%
 *   - Experience suitability: 20%
 *   - Existing workload balance: 10%
 * Enforces business rules (no capacity violations, skill-mismatch gating, fair distribution)
 * and computes transparent score breakdowns for every assignment.
 */
@Service
public class EmployeeAllocationService {

    private final AllocationProperties defaults;

    public EmployeeAllocationService(AllocationProperties defaults) {
        this.defaults = defaults;
    }

    public AllocationWeights getDefaultWeights() {
        return new AllocationWeights(
                defaults.getSkillWeight(),
                defaults.getCapacityWeight(),
                defaults.getExperienceWeight(),
                defaults.getBalanceWeight(),
                defaults.isAllowSkillMismatch()
        ).normalized();
    }

    public AllocationWeights resolveWeights(AllocationWeights requested) {
        return (requested != null ? requested : getDefaultWeights()).normalized();
    }

    public record CandidateScore(
            EmployeeDto employee,
            int skillMatchScore,
            double capacityScore,
            double experienceScore,
            double balanceScore,
            double totalWeightedScore,
            String matchedSkillsExplanation,
            Map<String, Double> breakdown
    ) {}

    public record AllocationResult(
            String taskId,
            String employeeId,
            String employeeName,
            double estimatedHours,
            int skillMatchScore,
            double allocationScore,
            Map<String, Double> scoreBreakdown,
            String reason
    ) {}

    public record PlanOutcome(
            List<AllocationResult> allocations,
            List<String> unassignedTaskIds,
            Map<String, String> unassignedReasons,
            List<RiskFlagDto> riskFlags,
            AllocationWeights weightsUsed
    ) {}

    public PlanOutcome allocateTasks(
            List<EmployeeDto> employees,
            List<BacklogItemDto> tasks,
            double bufferPercentage,
            AllocationWeights requestedWeights
    ) {
        AllocationWeights w = resolveWeights(requestedWeights);
        double bufferFactor = Math.max(0.60, Math.min(0.95, 1.0 - bufferPercentage / 100.0));
        double totalCap = employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectiveCap = totalCap * bufferFactor;

        Map<String, Double> allocatedByEmp = new HashMap<>();
        employees.forEach(e -> allocatedByEmp.put(e.id(), 0.0));

        List<BacklogItemDto> ordered = new ArrayList<>(tasks);
        ordered.sort(Comparator
                .comparingInt((BacklogItemDto t) -> priorityRank(t.priority()))
                .thenComparingInt(t -> t.dependencies() == null ? 0 : t.dependencies().size())
                .thenComparing(Comparator.comparingDouble(BacklogItemDto::estimatedHours).reversed()));

        List<AllocationResult> allocations = new ArrayList<>();
        List<String> unassignedIds = new ArrayList<>();
        Map<String, String> unassignedReasons = new LinkedHashMap<>();
        Set<String> assignedTaskIds = new HashSet<>();
        double totalAllocated = 0.0;

        for (BacklogItemDto task : ordered) {
            if (totalAllocated + task.estimatedHours() > effectiveCap + 0.01) {
                unassignedIds.add(task.id());
                unassignedReasons.put(task.id(),
                        String.format("Deferred to preserve the %.0f%% sprint buffer (would exceed %.1fh effective capacity).",
                                bufferPercentage, effectiveCap));
                continue;
            }

            // Pass 1: Respect per-employee buffer target (e.g., 85%)
            CandidateScore chosen = pickBest(employees, task, allocatedByEmp, w, bufferFactor, true);
            // Pass 2: Allow up to 100% hard max_capacity_hours without overloading
            if (chosen == null) {
                chosen = pickBest(employees, task, allocatedByEmp, w, 1.0, false);
            }

            if (chosen == null) {
                unassignedIds.add(task.id());
                String reason = w.allowSkillMismatch()
                        ? String.format("No employee has %.1fh of remaining capacity without exceeding max capacity.", task.estimatedHours())
                        : String.format("No employee with matching skills (%s) has %.1fh of remaining capacity (skill mismatch disallowed).",
                                String.join(", ", task.requiredSkills()), task.estimatedHours());
                unassignedReasons.put(task.id(), reason);
                continue;
            }

            EmployeeDto emp = chosen.employee();
            double beforeUsed = allocatedByEmp.getOrDefault(emp.id(), 0.0);
            double beforeRemaining = Math.max(0.0, emp.maxCapacityHours() - beforeUsed);
            double afterUsed = round1(beforeUsed + task.estimatedHours());
            double afterRemaining = round1(Math.max(0.0, emp.maxCapacityHours() - afterUsed));
            allocatedByEmp.put(emp.id(), afterUsed);
            totalAllocated = round1(totalAllocated + task.estimatedHours());
            assignedTaskIds.add(task.id());

            String reason = String.format(
                    "Assigned to %s (%s %s) · score %.1f/100 (skill %d%%, capacity %.0f%%, exp %.0f%%, balance %.0f%%). %s; %.1f/%.1fh free before assignment (%.1fh left).",
                    emp.name(),
                    emp.experienceLevel(),
                    emp.role(),
                    chosen.totalWeightedScore(),
                    chosen.skillMatchScore(),
                    chosen.capacityScore(),
                    chosen.experienceScore(),
                    chosen.balanceScore(),
                    chosen.matchedSkillsExplanation(),
                    beforeRemaining,
                    emp.maxCapacityHours(),
                    afterRemaining
            );

            allocations.add(new AllocationResult(
                    task.id(),
                    emp.id(),
                    emp.name(),
                    task.estimatedHours(),
                    chosen.skillMatchScore(),
                    chosen.totalWeightedScore(),
                    chosen.breakdown(),
                    reason
            ));
        }

        List<RiskFlagDto> riskFlags = evaluateRisks(employees, tasks, allocations, unassignedIds, unassignedReasons, bufferPercentage);
        return new PlanOutcome(allocations, unassignedIds, unassignedReasons, riskFlags, w);
    }

    public CandidateScore scoreCandidate(
            EmployeeDto emp,
            BacklogItemDto task,
            double currentlyAllocated,
            double avgTeamUtilization,
            AllocationWeights weights
    ) {
        AllocationWeights w = resolveWeights(weights);
        double maxCap = Math.max(0.0, emp.maxCapacityHours());
        double remaining = Math.max(0.0, maxCap - currentlyAllocated);
        SkillEval skillEval = evaluateSkillMatch(emp, task.requiredSkills());

        double capacityScore = maxCap > 0 ? Math.min(100.0, (remaining / maxCap) * 100.0) : 0.0;
        double experienceScore = evaluateExperienceSuitability(emp.experienceLevel(), task.complexity(), task.priority());

        double empUtil = maxCap > 0 ? (currentlyAllocated / maxCap) : 1.0;
        // Favor members at or below average team utilization (fair balancing)
        double balanceScore = Math.max(0.0, Math.min(100.0, 100.0 - Math.max(0.0, (empUtil - avgTeamUtilization + 0.15) * 100.0)));

        double total = (skillEval.score * w.skillWeight())
                + (capacityScore * w.capacityWeight())
                + (experienceScore * w.experienceWeight())
                + (balanceScore * w.balanceWeight());

        Map<String, Double> breakdown = new LinkedHashMap<>();
        breakdown.put("skill", round1(skillEval.score));
        breakdown.put("capacity", round1(capacityScore));
        breakdown.put("experience", round1(experienceScore));
        breakdown.put("balance", round1(balanceScore));
        breakdown.put("total", round1(total));
        breakdown.put("skillWeight", round2(w.skillWeight()));
        breakdown.put("capacityWeight", round2(w.capacityWeight()));
        breakdown.put("experienceWeight", round2(w.experienceWeight()));
        breakdown.put("balanceWeight", round2(w.balanceWeight()));

        return new CandidateScore(
                emp,
                skillEval.score,
                round1(capacityScore),
                round1(experienceScore),
                round1(balanceScore),
                round1(total),
                skillEval.explanation,
                breakdown
        );
    }

    private CandidateScore pickBest(
            List<EmployeeDto> employees,
            BacklogItemDto task,
            Map<String, Double> allocatedByEmp,
            AllocationWeights weights,
            double maxUtilFraction,
            boolean enforceSkillGate
    ) {
        double avgUtil = employees.stream()
                .mapToDouble(e -> e.maxCapacityHours() > 0 ? allocatedByEmp.getOrDefault(e.id(), 0.0) / e.maxCapacityHours() : 1.0)
                .average().orElse(0.0);

        CandidateScore best = null;
        for (EmployeeDto emp : employees) {
            double used = allocatedByEmp.getOrDefault(emp.id(), 0.0);
            double allowedMax = emp.maxCapacityHours() * maxUtilFraction;
            if (used + task.estimatedHours() > allowedMax + 0.01) {
                continue; // prevent capacity violation
            }
            CandidateScore score = scoreCandidate(emp, task, used, avgUtil, weights);
            boolean hasRequiredSkills = task.requiredSkills() == null || task.requiredSkills().isEmpty();
            if (!weights.allowSkillMismatch() && !hasRequiredSkills && enforceSkillGate && score.skillMatchScore() < 30) {
                continue;
            }
            if (!weights.allowSkillMismatch() && !hasRequiredSkills && score.skillMatchScore() == 0) {
                continue; // strictly disallow 0% skill match unless permitted
            }
            if (best == null || score.totalWeightedScore() > best.totalWeightedScore()) {
                best = score;
            }
        }
        return best;
    }

    public record SkillEval(int score, String explanation) {}

    public SkillEval evaluateSkillMatch(EmployeeDto emp, List<String> required) {
        if (required == null || required.isEmpty()) {
            return new SkillEval(75, "General " + emp.role() + " alignment");
        }
        List<SkillEntry> empSkills = emp.skills() == null ? List.of() : emp.skills();
        double possible = required.size() * 3.0;
        double earned = 0.0;
        List<String> matched = new ArrayList<>();

        for (String req : required) {
            String rn = req.trim().toLowerCase(Locale.ROOT);
            SkillEntry hit = null;
            for (SkillEntry s : empSkills) {
                String sn = s.name().trim().toLowerCase(Locale.ROOT);
                if (sn.equals(rn) || sn.contains(rn) || rn.contains(sn)) {
                    hit = s;
                    break;
                }
            }
            if (hit != null) {
                earned += switch (hit.level().trim().toLowerCase(Locale.ROOT)) {
                    case "expert" -> 3.0;
                    case "intermediate" -> 2.0;
                    default -> 1.2;
                };
                matched.add(hit.level() + " " + hit.name());
            } else if (emp.role().toLowerCase(Locale.ROOT).contains(rn)) {
                earned += 0.9;
                matched.add("role alignment (" + req + ")");
            }
        }

        int score = (int) Math.round(Math.min(100.0, (earned / possible) * 100.0));
        if (matched.isEmpty()) {
            return new SkillEval(0, "No direct skill match found");
        }
        return new SkillEval(score, "Matched " + String.join(", ", matched));
    }

    private double evaluateExperienceSuitability(String experienceLevel, String complexity, String priority) {
        boolean isHigh = "HIGH".equalsIgnoreCase(complexity) || "High".equalsIgnoreCase(priority);
        boolean isLow = "LOW".equalsIgnoreCase(complexity) && !"High".equalsIgnoreCase(priority);
        String lvl = experienceLevel == null ? "Mid" : experienceLevel;
        return switch (lvl) {
            case "Senior" -> isHigh ? 100.0 : isLow ? 65.0 : 85.0;
            case "Mid" -> isHigh ? 70.0 : isLow ? 85.0 : 95.0;
            default -> isHigh ? 30.0 : isLow ? 95.0 : 65.0;
        };
    }

    private List<RiskFlagDto> evaluateRisks(
            List<EmployeeDto> employees,
            List<BacklogItemDto> tasks,
            List<AllocationResult> allocations,
            List<String> unassignedIds,
            Map<String, String> unassignedReasons,
            double bufferPercentage
    ) {
        List<RiskFlagDto> flags = new ArrayList<>();
        Map<String, Double> used = new HashMap<>();
        Set<String> assignedIds = new HashSet<>();
        Map<String, BacklogItemDto> taskMap = new HashMap<>();
        tasks.forEach(t -> taskMap.put(t.id(), t));

        for (AllocationResult a : allocations) {
            used.merge(a.employeeId(), a.estimatedHours(), Double::sum);
            assignedIds.add(a.taskId());
            if (a.skillMatchScore() < 50) {
                flags.add(new RiskFlagDto("SKILL_GAP", "MEDIUM",
                        "Partial Skill Match: " + a.taskId(),
                        String.format("Assigned to %s with %d%% skill match. Pair programming recommended.", a.employeeName(), a.skillMatchScore()),
                        a.taskId()));
            }
        }

        for (EmployeeDto emp : employees) {
            double u = used.getOrDefault(emp.id(), 0.0);
            if (u > emp.maxCapacityHours() + 0.01) {
                flags.add(new RiskFlagDto("OVERLOADED_MEMBER", "HIGH",
                        emp.name() + " Overloaded",
                        String.format("Allocated %.1f/%.1fh (%.0f%%).", u, emp.maxCapacityHours(), emp.maxCapacityHours() > 0 ? u / emp.maxCapacityHours() * 100 : 100),
                        emp.id()));
            }
        }

        for (String id : unassignedIds) {
            BacklogItemDto t = taskMap.get(id);
            flags.add(new RiskFlagDto("UNASSIGNED_TASK",
                    (t != null && "High".equalsIgnoreCase(t.priority())) ? "HIGH" : "MEDIUM",
                    "Unassigned: " + (t != null ? t.title() : id),
                    unassignedReasons.getOrDefault(id, "Insufficient capacity or missing skills."),
                    id));
        }

        for (AllocationResult a : allocations) {
            BacklogItemDto t = taskMap.get(a.taskId());
            if (t == null || t.dependencies() == null) continue;
            for (String dep : t.dependencies()) {
                if (dep != null && !dep.isBlank() && !assignedIds.contains(dep)) {
                    flags.add(new RiskFlagDto("DEPENDENCY_RISK", "HIGH",
                            "Dependency Risk: " + a.taskId() + " needs " + dep,
                            String.format("Task %s depends on %s, which is not scheduled in this sprint.", a.taskId(), dep),
                            a.taskId()));
                }
            }
        }

        double totalCap = employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectiveCap = totalCap * (1.0 - bufferPercentage / 100.0);
        double totalUsed = used.values().stream().mapToDouble(Double::doubleValue).sum();
        if (totalUsed > effectiveCap + 0.01) {
            flags.add(new RiskFlagDto("BUFFER_EXCEEDED", "MEDIUM",
                    "Sprint Buffer Exceeded",
                    String.format("Allocated %.1fh exceeds %.1fh buffered target (%.0f%% buffer).", totalUsed, effectiveCap, bufferPercentage),
                    "SPRINT"));
        }

        return flags;
    }

    private int priorityRank(String p) {
        if (p == null) return 2;
        return switch (p.trim().toLowerCase(Locale.ROOT)) {
            case "high" -> 0;
            case "medium" -> 1;
            default -> 2;
        };
    }

    private double round1(double v) { return Math.round(v * 10.0) / 10.0; }
    private double round2(double v) { return Math.round(v * 100.0) / 100.0; }
}
