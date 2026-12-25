package com.sprintmind.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.config.AiProperties;
import com.sprintmind.dto.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

/**
 * Internal LLM Sprint Planner Service.
 * Uses the strict Scrum Master & Resource Allocation JSON contract for Google Gemini
 * (`responseSchema`) and OpenAI (`json_schema`), with defensive markdown-fence stripping
 * and a deterministic matching fallback that outputs the exact same JSON schema.
 */
@Service
public class AiSprintPlannerService {

    private static final Logger log = LoggerFactory.getLogger(AiSprintPlannerService.class);

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public AiSprintPlannerService(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public record GenerationResult(
            AiSprintPlanResponse plan,
            Map<String, Integer> skillMatchScores,
            List<RiskFlagDto> riskFlags,
            String summary,
            String providerUsed,
            String modelUsed,
            String promptSent,
            String rawResponse
    ) {}

    public Map<String, Object> getProviderStatus() {
        boolean geminiReady = properties.getGemini().getApiKey() != null && !properties.getGemini().getApiKey().isBlank();
        boolean openaiReady = properties.getOpenai().getApiKey() != null && !properties.getOpenai().getApiKey().isBlank();
        String configured = properties.getProvider() != null ? properties.getProvider().toLowerCase() : "gemini";
        String active = "heuristic";
        if ("gemini".equals(configured) && geminiReady) active = "gemini";
        else if ("openai".equals(configured) && openaiReady) active = "openai";
        else if (geminiReady) active = "gemini";
        else if (openaiReady) active = "openai";

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("configuredProvider", configured);
        map.put("activeProvider", active);
        map.put("geminiConfigured", geminiReady);
        map.put("geminiModel", properties.getGemini().getModel());
        map.put("openaiConfigured", openaiReady);
        map.put("openaiModel", properties.getOpenai().getModel());
        map.put("defaultBufferPercentage", properties.getBufferPercentage());
        return map;
    }

    public GenerationResult generatePlan(
            List<EmployeeDto> employees,
            List<BacklogItemDto> backlogItems,
            int durationWeeks,
            double bufferPercentage,
            String userSprintName,
            String userSprintGoal,
            String preferredProvider
    ) {
        String prompt = buildPrompt(employees, backlogItems, durationWeeks, bufferPercentage, userSprintName, userSprintGoal);
        String chosen = resolveProvider(preferredProvider);

        if ("gemini".equals(chosen)) {
            try {
                String raw = stripMarkdownFences(callGemini(prompt));
                AiSprintPlanResponse parsed = parseAndValidateResponse(raw, employees, backlogItems, userSprintName, userSprintGoal);
                return finalizeResult(parsed, employees, backlogItems, bufferPercentage, "gemini", properties.getGemini().getModel(), prompt, raw);
            } catch (Exception ex) {
                log.warn("Gemini structured output call failed, falling back to heuristic engine: {}", ex.getMessage());
            }
        } else if ("openai".equals(chosen)) {
            try {
                String raw = stripMarkdownFences(callOpenAi(prompt));
                AiSprintPlanResponse parsed = parseAndValidateResponse(raw, employees, backlogItems, userSprintName, userSprintGoal);
                return finalizeResult(parsed, employees, backlogItems, bufferPercentage, "openai", properties.getOpenai().getModel(), prompt, raw);
            } catch (Exception ex) {
                log.warn("OpenAI structured output call failed, falling back to heuristic engine: {}", ex.getMessage());
            }
        }

        AiSprintPlanResponse heuristic = runHeuristicPlanner(employees, backlogItems, durationWeeks, bufferPercentage, userSprintName, userSprintGoal);
        String serialized = toPrettyJson(heuristic);
        return finalizeResult(heuristic, employees, backlogItems, bufferPercentage, "heuristic", "scrum-allocation-engine-v1", prompt, serialized);
    }

    private GenerationResult finalizeResult(
            AiSprintPlanResponse plan,
            List<EmployeeDto> employees,
            List<BacklogItemDto> backlogItems,
            double bufferPercentage,
            String providerUsed,
            String modelUsed,
            String prompt,
            String rawResponse
    ) {
        Map<String, EmployeeDto> empMap = new HashMap<>();
        employees.forEach(e -> empMap.put(e.id(), e));
        Map<String, BacklogItemDto> taskMap = new HashMap<>();
        backlogItems.forEach(t -> taskMap.put(t.id(), t));

        Map<String, Integer> matchScores = new HashMap<>();
        double totalAllocated = 0.0;
        for (AiSprintPlanResponse.PlannedAllocation a : plan.allocations()) {
            EmployeeDto emp = empMap.get(a.assignedEmployeeId());
            BacklogItemDto task = taskMap.get(a.taskId());
            int score = (emp != null && task != null) ? scoreEmployee(emp, task).score : 70;
            matchScores.put(a.taskId(), score);
            totalAllocated += a.estimatedHours();
        }

        double totalCap = employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectiveCap = Math.round(totalCap * (1.0 - bufferPercentage / 100.0) * 10.0) / 10.0;

        List<RiskFlagDto> riskFlags = buildRiskFlags(plan, employees, backlogItems, matchScores, bufferPercentage);

        String summary = String.format(
                "Planned %d of %d tasks (%.1f / %.1f hrs target capacity, %.0f%% buffer reserved) across %d team members.",
                plan.allocations().size(),
                backlogItems.size(),
                totalAllocated,
                effectiveCap,
                bufferPercentage,
                employees.size()
        );

        String formattedRaw = rawResponse;
        try {
            formattedRaw = toPrettyJson(objectMapper.readValue(rawResponse, Object.class));
        } catch (Exception ignored) {
            formattedRaw = toPrettyJson(plan);
        }

        return new GenerationResult(plan, matchScores, riskFlags, summary, providerUsed, modelUsed, prompt, formattedRaw);
    }

    private String resolveProvider(String preferred) {
        String requested = (preferred != null && !preferred.isBlank()) ? preferred.toLowerCase() : properties.getProvider().toLowerCase();
        boolean hasGemini = properties.getGemini().getApiKey() != null && !properties.getGemini().getApiKey().isBlank();
        boolean hasOpenai = properties.getOpenai().getApiKey() != null && !properties.getOpenai().getApiKey().isBlank();

        if ("heuristic".equals(requested)) return "heuristic";
        if ("gemini".equals(requested) && hasGemini) return "gemini";
        if ("openai".equals(requested) && hasOpenai) return "openai";
        if (hasGemini) return "gemini";
        if (hasOpenai) return "openai";
        return "heuristic";
    }

    public String buildPrompt(
            List<EmployeeDto> employees,
            List<BacklogItemDto> backlogItems,
            int durationWeeks,
            double bufferPercentage,
            String userSprintName,
            String userSprintGoal
    ) {
        int targetMin = (int) Math.max(60, Math.round(100 - bufferPercentage - 5));
        int targetMax = (int) Math.min(95, Math.round(100 - Math.min(bufferPercentage, 10)));

        StringBuilder extraContext = new StringBuilder();
        extraContext.append("Sprint duration: ").append(durationWeeks).append(" week(s).\n");
        if (userSprintName != null && !userSprintName.isBlank()) {
            extraContext.append("Requested sprint_name: \"").append(userSprintName.trim()).append("\"\n");
        }
        if (userSprintGoal != null && !userSprintGoal.isBlank()) {
            extraContext.append("Requested sprint_goal: \"").append(userSprintGoal.trim()).append("\"\n");
        }
        extraContext.append("Configured team buffer: ").append(String.format("%.0f%%", bufferPercentage))
                .append(" (aim for ").append(targetMin).append("–").append(targetMax).append("% utilization per member).\n");

        return """
                You are an expert Agile Scrum Master and Resource Allocation AI.
                Given the following team members (with skills and available hours) and product backlog items, generate an optimal Sprint Plan.

                ### Rules:
                1. Do NOT exceed any employee's `max_capacity_hours`. Aim for 80–90%% utilization to leave a buffer for code reviews and unknowns.
                2. Prioritize `High` priority tasks first, respecting any task dependencies.
                3. Match tasks to employees based on `required_skills` and `experience_level`.
                4. For EVERY allocated task, provide a concise, data-backed `allocation_reason` citing the employee's specific skills, seniority, and remaining capacity.
                5. If a task cannot be assigned due to missing skills or insufficient team capacity, place it in `unassigned_tasks` with a reason.

                ### Sprint Context:
                %s
                ### Team Members (JSON):
                %s

                ### Product Backlog Items (JSON):
                %s

                ### Output Format (Strict JSON only, no markdown fences):
                {
                  "sprint_name": "Sprint 1",
                  "sprint_goal": "Concise 1-sentence goal summarizing the sprint's value",
                  "allocations": [
                    {
                      "task_id": "T-101",
                      "task_title": "Build JWT Authentication API",
                      "assigned_employee_id": "E-02",
                      "assigned_employee_name": "Aarav Sharma",
                      "estimated_hours": 10,
                      "allocation_reason": "Selected for Expert Java/Spring Security skills matching the task requirements, with 22 hours of available capacity remaining."
                    }
                  ],
                  "team_utilization": [
                    {
                      "employee_id": "E-02",
                      "employee_name": "Aarav Sharma",
                      "allocated_hours": 26,
                      "max_capacity_hours": 32,
                      "utilization_percentage": 81
                    }
                  ],
                  "unassigned_tasks": [
                    {
                      "task_id": "T-109",
                      "reason": "No team member with Kubernetes skills has sufficient remaining capacity."
                    }
                  ],
                  "risks_and_warnings": [
                    "Task T-104 depends on T-101; ensure API contract is finalized by Day 3."
                  ]
                }
                """.formatted(
                extraContext.toString().trim(),
                toPrettyJson(toPromptEmployees(employees)),
                toPrettyJson(toPromptBacklog(backlogItems))
        );
    }

    private List<Map<String, Object>> toPromptEmployees(List<EmployeeDto> employees) {
        return employees.stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.id());
            m.put("name", e.name());
            m.put("role", e.role());
            m.put("experience_level", e.experienceLevel());
            m.put("max_capacity_hours", e.maxCapacityHours());
            m.put("skills", e.skills().stream().map(SkillEntry::displayLabel).toList());
            return m;
        }).toList();
    }

    private List<Map<String, Object>> toPromptBacklog(List<BacklogItemDto> items) {
        return items.stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.id());
            m.put("title", t.title());
            m.put("description", t.description());
            m.put("priority", t.priority());
            m.put("required_skills", t.requiredSkills());
            m.put("estimated_hours", t.estimatedHours());
            m.put("story_points", t.storyPoints());
            m.put("dependencies", t.dependencies());
            return m;
        }).toList();
    }

    private String callGemini(String prompt) throws Exception {
        String apiKey = properties.getGemini().getApiKey();
        String model = properties.getGemini().getModel();
        String baseUrl = properties.getGemini().getBaseUrl();
        String endpoint = baseUrl + "/models/" + model + ":generateContent?key=" + apiKey;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contents", List.of(
                Map.of("parts", List.of(Map.of("text", prompt)))
        ));
        body.put("generationConfig", Map.of(
                "temperature", 0.2,
                "responseMimeType", "application/json",
                "responseSchema", buildGeminiResponseSchema()
        ));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Gemini API returned HTTP " + response.statusCode() + ": " + response.body());
        }

        JsonNode root = objectMapper.readTree(response.body());
        JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (textNode.isMissingNode() || textNode.asText().isBlank()) {
            throw new IllegalStateException("Gemini response missing text payload");
        }
        return textNode.asText();
    }

    private String callOpenAi(String prompt) throws Exception {
        String apiKey = properties.getOpenai().getApiKey();
        String model = properties.getOpenai().getModel();
        String endpoint = properties.getOpenai().getBaseUrl() + "/chat/completions";

        Map<String, Object> responseFormat = new LinkedHashMap<>();
        responseFormat.put("type", "json_schema");
        responseFormat.put("json_schema", Map.of(
                "name", "sprint_plan",
                "strict", true,
                "schema", buildOpenAiJsonSchema()
        ));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", "You are an expert Agile Scrum Master and Resource Allocation AI. Respond strictly with valid JSON only, no markdown fences."),
                Map.of("role", "user", "content", prompt)
        ));
        body.put("response_format", responseFormat);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("OpenAI API returned HTTP " + response.statusCode() + ": " + response.body());
        }

        JsonNode root = objectMapper.readTree(response.body());
        JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
        if (contentNode.isMissingNode() || contentNode.asText().isBlank()) {
            throw new IllegalStateException("OpenAI response missing content payload");
        }
        return contentNode.asText();
    }

    private AiSprintPlanResponse parseAndValidateResponse(
            String rawJson,
            List<EmployeeDto> employees,
            List<BacklogItemDto> backlogItems,
            String userSprintName,
            String userSprintGoal
    ) throws Exception {
        AiSprintPlanResponse parsed = objectMapper.readValue(rawJson, AiSprintPlanResponse.class);

        Map<String, EmployeeDto> empMap = new HashMap<>();
        employees.forEach(e -> empMap.put(e.id(), e));
        Map<String, BacklogItemDto> taskMap = new HashMap<>();
        backlogItems.forEach(t -> taskMap.put(t.id(), t));

        List<AiSprintPlanResponse.PlannedAllocation> cleanAllocations = new ArrayList<>();
        Set<String> allocatedTaskIds = new HashSet<>();
        Map<String, Double> usedByEmp = new HashMap<>();

        if (parsed.allocations() != null) {
            for (AiSprintPlanResponse.PlannedAllocation a : parsed.allocations()) {
                if (a.taskId() == null || !taskMap.containsKey(a.taskId()) || allocatedTaskIds.contains(a.taskId())) continue;
                if (a.assignedEmployeeId() == null || !empMap.containsKey(a.assignedEmployeeId())) continue;

                BacklogItemDto task = taskMap.get(a.taskId());
                EmployeeDto emp = empMap.get(a.assignedEmployeeId());
                double hrs = a.estimatedHours() > 0 ? a.estimatedHours() : task.estimatedHours();

                cleanAllocations.add(new AiSprintPlanResponse.PlannedAllocation(
                        task.id(),
                        (a.taskTitle() != null && !a.taskTitle().isBlank()) ? a.taskTitle() : task.title(),
                        emp.id(),
                        (a.assignedEmployeeName() != null && !a.assignedEmployeeName().isBlank()) ? a.assignedEmployeeName() : emp.name(),
                        hrs,
                        (a.allocationReason() != null && !a.allocationReason().isBlank())
                                ? a.allocationReason()
                                : "Selected for matching skills and available sprint capacity."
                ));
                allocatedTaskIds.add(task.id());
                usedByEmp.merge(emp.id(), hrs, Double::sum);
            }
        }

        List<AiSprintPlanResponse.TeamUtilization> utilization = computeTeamUtilization(employees, usedByEmp);

        List<AiSprintPlanResponse.UnassignedTask> cleanUnassigned = new ArrayList<>();
        Set<String> recordedUnassigned = new HashSet<>();
        if (parsed.unassignedTasks() != null) {
            for (AiSprintPlanResponse.UnassignedTask u : parsed.unassignedTasks()) {
                if (u.taskId() != null && taskMap.containsKey(u.taskId()) && !allocatedTaskIds.contains(u.taskId()) && recordedUnassigned.add(u.taskId())) {
                    cleanUnassigned.add(u);
                }
            }
        }
        for (BacklogItemDto item : backlogItems) {
            if (!allocatedTaskIds.contains(item.id()) && recordedUnassigned.add(item.id())) {
                cleanUnassigned.add(new AiSprintPlanResponse.UnassignedTask(
                        item.id(),
                        "No matching team member had sufficient remaining capacity within the target utilization buffer."
                ));
            }
        }

        List<String> warnings = parsed.risksAndWarnings() != null
                ? new ArrayList<>(parsed.risksAndWarnings())
                : new ArrayList<>();

        String name = (parsed.sprintName() != null && !parsed.sprintName().isBlank())
                ? parsed.sprintName()
                : (userSprintName != null && !userSprintName.isBlank() ? userSprintName.trim() : "Sprint Plan");
        String goal = (parsed.sprintGoal() != null && !parsed.sprintGoal().isBlank())
                ? parsed.sprintGoal()
                : (userSprintGoal != null && !userSprintGoal.isBlank() ? userSprintGoal.trim() : "Deliver prioritized sprint commitments with balanced capacity.");

        return new AiSprintPlanResponse(name, goal, cleanAllocations, utilization, cleanUnassigned, warnings);
    }

    /**
     * Deterministic Scrum Master allocator used when no live LLM API key is configured.
     * Targets 80-90% utilization per employee (never exceeding max_capacity_hours),
     * respects priorities and dependencies, and emits the exact strict JSON schema.
     */
    private AiSprintPlanResponse runHeuristicPlanner(
            List<EmployeeDto> employees,
            List<BacklogItemDto> backlogItems,
            int durationWeeks,
            double bufferPercentage,
            String userSprintName,
            String userSprintGoal
    ) {
        double bufferFactor = Math.max(0.60, Math.min(0.95, 1.0 - bufferPercentage / 100.0));
        double totalCap = employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectiveCap = totalCap * bufferFactor;

        Map<String, Double> remainingHard = new HashMap<>();
        Map<String, Double> usedByEmp = new HashMap<>();
        Map<String, Double> targetCapByEmp = new HashMap<>();
        for (EmployeeDto emp : employees) {
            remainingHard.put(emp.id(), emp.maxCapacityHours());
            usedByEmp.put(emp.id(), 0.0);
            targetCapByEmp.put(emp.id(), emp.maxCapacityHours() * bufferFactor);
        }

        List<BacklogItemDto> ordered = new ArrayList<>(backlogItems);
        ordered.sort(Comparator
                .comparingInt((BacklogItemDto t) -> priorityRank(t.priority()))
                .thenComparingInt(t -> t.dependencies() == null ? 0 : t.dependencies().size())
                .thenComparing(Comparator.comparingDouble(BacklogItemDto::estimatedHours).reversed()));

        List<AiSprintPlanResponse.PlannedAllocation> allocations = new ArrayList<>();
        List<AiSprintPlanResponse.UnassignedTask> unassigned = new ArrayList<>();
        Set<String> assignedIds = new HashSet<>();
        double allocatedTotal = 0.0;

        for (BacklogItemDto task : ordered) {
            if (allocatedTotal + task.estimatedHours() > effectiveCap + 0.01) {
                unassigned.add(new AiSprintPlanResponse.UnassignedTask(
                        task.id(),
                        String.format("Deferred to protect the %.0f%% buffer (would exceed %.1fh effective team capacity).",
                                bufferPercentage, effectiveCap)
                ));
                continue;
            }

            // First try candidates staying within their 80-90% target utilization; fallback to hard max_capacity_hours
            EmployeeDto bestEmp = pickBestEmployee(employees, task, remainingHard, usedByEmp, targetCapByEmp, true);
            if (bestEmp == null) {
                bestEmp = pickBestEmployee(employees, task, remainingHard, usedByEmp, targetCapByEmp, false);
            }

            if (bestEmp == null) {
                unassigned.add(new AiSprintPlanResponse.UnassignedTask(
                        task.id(),
                        String.format("No team member with %s skills has %.1fh of remaining capacity.",
                                String.join("/", task.requiredSkills().isEmpty() ? List.of("matching") : task.requiredSkills()),
                                task.estimatedHours())
                ));
                continue;
            }

            double before = remainingHard.get(bestEmp.id());
            double after = Math.max(0, before - task.estimatedHours());
            remainingHard.put(bestEmp.id(), after);
            usedByEmp.merge(bestEmp.id(), task.estimatedHours(), Double::sum);
            allocatedTotal += task.estimatedHours();
            assignedIds.add(task.id());

            MatchResult match = scoreEmployee(bestEmp, task);
            String reason = String.format(
                    "Selected for %s seniority and %s, with %.1f hours of available capacity remaining before assignment (%.1f hours left after).",
                    bestEmp.experienceLevel(),
                    match.explanation,
                    before,
                    after
            );

            allocations.add(new AiSprintPlanResponse.PlannedAllocation(
                    task.id(),
                    task.title(),
                    bestEmp.id(),
                    bestEmp.name(),
                    task.estimatedHours(),
                    reason
            ));
        }

        List<String> warnings = new ArrayList<>();
        Map<String, BacklogItemDto> taskMap = new HashMap<>();
        backlogItems.forEach(t -> taskMap.put(t.id(), t));

        for (AiSprintPlanResponse.PlannedAllocation a : allocations) {
            BacklogItemDto task = taskMap.get(a.taskId());
            if (task == null || task.dependencies() == null) continue;
            for (String depId : task.dependencies()) {
                if (depId == null || depId.isBlank()) continue;
                if (assignedIds.contains(depId)) {
                    warnings.add(String.format("Task %s depends on %s; ensure handoff/API contract is finalized early in the sprint.", a.taskId(), depId));
                } else {
                    warnings.add(String.format("HIGH RISK: Task %s depends on %s, which is not scheduled in this sprint.", a.taskId(), depId));
                }
            }
        }

        for (EmployeeDto emp : employees) {
            double used = usedByEmp.getOrDefault(emp.id(), 0.0);
            int pct = emp.maxCapacityHours() > 0 ? (int) Math.round((used / emp.maxCapacityHours()) * 100) : 0;
            if (pct > 90 && pct <= 100) {
                warnings.add(String.format("%s is at %d%% utilization (%.1f/%.1fh), above the 80–90%% buffer target.",
                        emp.name(), pct, used, emp.maxCapacityHours()));
            }
        }

        String sprintName = (userSprintName != null && !userSprintName.isBlank())
                ? userSprintName.trim()
                : String.format("Sprint (%dw)", durationWeeks);
        String goal = (userSprintGoal != null && !userSprintGoal.isBlank())
                ? userSprintGoal.trim()
                : buildSuggestedGoal(allocations, backlogItems, durationWeeks);

        List<AiSprintPlanResponse.TeamUtilization> utilization = computeTeamUtilization(employees, usedByEmp);
        return new AiSprintPlanResponse(sprintName, goal, allocations, utilization, unassigned, warnings);
    }

    private EmployeeDto pickBestEmployee(
            List<EmployeeDto> employees,
            BacklogItemDto task,
            Map<String, Double> remainingHard,
            Map<String, Double> usedByEmp,
            Map<String, Double> targetCapByEmp,
            boolean enforceBufferTarget
    ) {
        EmployeeDto bestEmp = null;
        double bestComposite = Double.NEGATIVE_INFINITY;

        for (EmployeeDto emp : employees) {
            double empRemaining = remainingHard.get(emp.id());
            if (empRemaining < task.estimatedHours() - 0.01) continue;
            if (enforceBufferTarget && usedByEmp.get(emp.id()) + task.estimatedHours() > targetCapByEmp.get(emp.id()) + 0.01) {
                continue;
            }
            MatchResult match = scoreEmployee(emp, task);
            double expBonus = experienceScore(emp.experienceLevel(), task.priority());
            double capacityRatio = emp.maxCapacityHours() > 0 ? empRemaining / emp.maxCapacityHours() : 0;
            double composite = (match.score * 0.65) + (expBonus * 20.0) + (capacityRatio * 15.0);

            if (composite > bestComposite) {
                bestComposite = composite;
                bestEmp = emp;
            }
        }
        return bestEmp;
    }

    private List<AiSprintPlanResponse.TeamUtilization> computeTeamUtilization(
            List<EmployeeDto> employees,
            Map<String, Double> usedByEmp
    ) {
        return employees.stream().map(emp -> {
            double used = Math.round(usedByEmp.getOrDefault(emp.id(), 0.0) * 10.0) / 10.0;
            int pct = emp.maxCapacityHours() > 0 ? (int) Math.round((used / emp.maxCapacityHours()) * 100.0) : 0;
            return new AiSprintPlanResponse.TeamUtilization(
                    emp.id(),
                    emp.name(),
                    used,
                    emp.maxCapacityHours(),
                    pct
            );
        }).toList();
    }

    private List<RiskFlagDto> buildRiskFlags(
            AiSprintPlanResponse plan,
            List<EmployeeDto> employees,
            List<BacklogItemDto> backlogItems,
            Map<String, Integer> matchScores,
            double bufferPercentage
    ) {
        List<RiskFlagDto> flags = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Map<String, BacklogItemDto> taskMap = new HashMap<>();
        backlogItems.forEach(t -> taskMap.put(t.id(), t));
        Set<String> assignedIds = new HashSet<>();
        Map<String, Double> usedByEmp = new HashMap<>();

        for (AiSprintPlanResponse.PlannedAllocation a : plan.allocations()) {
            assignedIds.add(a.taskId());
            usedByEmp.merge(a.assignedEmployeeId(), a.estimatedHours(), Double::sum);
            int score = matchScores.getOrDefault(a.taskId(), 70);
            if (score < 50 && seen.add("SKILL_GAP:" + a.taskId())) {
                flags.add(new RiskFlagDto(
                        "SKILL_GAP",
                        "MEDIUM",
                        "Partial Skill Match on " + a.taskId(),
                        String.format("Assigned to %s with a %d%% skill match score. Consider pairing or code review.", a.assignedEmployeeName(), score),
                        a.taskId()
                ));
            }
        }

        for (EmployeeDto emp : employees) {
            double used = usedByEmp.getOrDefault(emp.id(), 0.0);
            if (used > emp.maxCapacityHours() + 0.01 && seen.add("OVERLOADED_MEMBER:" + emp.id())) {
                flags.add(new RiskFlagDto(
                        "OVERLOADED_MEMBER",
                        "HIGH",
                        emp.name() + " is Overloaded",
                        String.format("Allocated %.1f / %.1f hrs (%.0f%%). Reassign a task to rebalance workload.",
                                used, emp.maxCapacityHours(), emp.maxCapacityHours() > 0 ? (used / emp.maxCapacityHours() * 100) : 100),
                        emp.id()
                ));
            }
        }

        for (AiSprintPlanResponse.UnassignedTask u : plan.unassignedTasks()) {
            if (seen.add("UNASSIGNED_TASK:" + u.taskId())) {
                BacklogItemDto t = taskMap.get(u.taskId());
                flags.add(new RiskFlagDto(
                        "UNASSIGNED_TASK",
                        (t != null && "High".equalsIgnoreCase(t.priority())) ? "HIGH" : "MEDIUM",
                        "Unassigned: " + (t != null ? t.title() : u.taskId()),
                        u.reason(),
                        u.taskId()
                ));
            }
        }

        for (AiSprintPlanResponse.PlannedAllocation a : plan.allocations()) {
            BacklogItemDto t = taskMap.get(a.taskId());
            if (t == null || t.dependencies() == null) continue;
            for (String dep : t.dependencies()) {
                if (dep != null && !dep.isBlank() && !assignedIds.contains(dep)
                        && seen.add("DEPENDENCY_RISK:" + a.taskId() + "->" + dep)) {
                    flags.add(new RiskFlagDto(
                            "DEPENDENCY_RISK",
                            "HIGH",
                            "Dependency Risk: " + a.taskId() + " needs " + dep,
                            String.format("Task %s depends on %s, which is not scheduled in this sprint.", a.taskId(), dep),
                            a.taskId()
                    ));
                }
            }
        }

        if (plan.risksAndWarnings() != null) {
            int i = 0;
            for (String w : plan.risksAndWarnings()) {
                if (w == null || w.isBlank()) continue;
                boolean isDep = w.toLowerCase().contains("depend");
                boolean isHigh = w.toUpperCase().contains("HIGH") || w.toLowerCase().contains("not scheduled") || w.toLowerCase().contains("overload");
                String key = "LLM_WARN:" + w;
                if (seen.add(key)) {
                    flags.add(new RiskFlagDto(
                            isDep ? "DEPENDENCY_RISK" : "PLANNING_WARNING",
                            isHigh ? "HIGH" : "LOW",
                            isDep ? "Dependency Coordination" : "Planning Warning",
                            w,
                            "WARN-" + (++i)
                    ));
                }
            }
        }

        double totalCap = employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectiveCap = totalCap * (1.0 - bufferPercentage / 100.0);
        double totalUsed = usedByEmp.values().stream().mapToDouble(Double::doubleValue).sum();
        if (totalUsed > effectiveCap + 0.01 && seen.add("BUFFER_EXCEEDED:SPRINT")) {
            flags.add(new RiskFlagDto(
                    "BUFFER_EXCEEDED",
                    "MEDIUM",
                    "Sprint Buffer Eroded",
                    String.format("Allocated %.1f hrs exceeds the %.1f hr target (%.0f%% buffer).", totalUsed, effectiveCap, bufferPercentage),
                    "SPRINT"
            ));
        }

        return flags;
    }

    private String stripMarkdownFences(String text) {
        if (text == null) return "";
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline >= 0) trimmed = trimmed.substring(firstNewline + 1);
            if (trimmed.endsWith("```")) trimmed = trimmed.substring(0, trimmed.length() - 3);
        }
        return trimmed.trim();
    }

    private String buildSuggestedGoal(List<AiSprintPlanResponse.PlannedAllocation> allocations, List<BacklogItemDto> items, int weeks) {
        Map<String, BacklogItemDto> map = new HashMap<>();
        items.forEach(i -> map.put(i.id(), i));
        List<String> highTitles = allocations.stream()
                .map(a -> map.get(a.taskId()))
                .filter(Objects::nonNull)
                .filter(i -> "High".equalsIgnoreCase(i.priority()))
                .limit(2)
                .map(BacklogItemDto::title)
                .toList();

        if (highTitles.isEmpty()) {
            return String.format("Complete %d prioritized backlog items within %d weeks while maintaining a healthy velocity buffer.", allocations.size(), weeks);
        }
        return String.format("Deliver core milestones including %s within %d weeks with balanced team workload.",
                String.join(" and ", highTitles), weeks);
    }

    private record MatchResult(int score, String explanation) {}

    private MatchResult scoreEmployee(EmployeeDto emp, BacklogItemDto task) {
        List<String> required = task.requiredSkills() == null ? List.of() : task.requiredSkills();
        if (required.isEmpty()) {
            return new MatchResult(70, "their general " + emp.role() + " background");
        }
        List<SkillEntry> empSkills = emp.skills() == null ? List.of() : emp.skills();
        double totalPossible = required.size() * 3.0;
        double earned = 0.0;
        List<String> matched = new ArrayList<>();

        for (String req : required) {
            String reqNorm = req.trim().toLowerCase();
            SkillEntry bestMatch = null;
            for (SkillEntry s : empSkills) {
                String sNorm = s.name().trim().toLowerCase();
                if (sNorm.equals(reqNorm) || sNorm.contains(reqNorm) || reqNorm.contains(sNorm)) {
                    bestMatch = s;
                    break;
                }
            }
            if (bestMatch != null) {
                double pts = switch (bestMatch.level().trim().toLowerCase()) {
                    case "expert" -> 3.0;
                    case "intermediate" -> 2.0;
                    default -> 1.2;
                };
                earned += pts;
                matched.add(bestMatch.level() + " " + bestMatch.name());
            } else if (emp.role().toLowerCase().contains(reqNorm)) {
                earned += 1.0;
                matched.add("role alignment (" + req + ")");
            }
        }

        int score = (int) Math.round(Math.min(100, (earned / totalPossible) * 100));
        if (matched.isEmpty()) {
            return new MatchResult(Math.max(15, score), "availability as " + emp.role() + " (partial skill overlap)");
        }
        return new MatchResult(score, String.join(", ", matched) + " skills matching the task requirements");
    }

    private double experienceScore(String level, String priority) {
        boolean highPriority = "High".equalsIgnoreCase(priority);
        return switch (level == null ? "Mid" : level) {
            case "Senior" -> highPriority ? 1.0 : 0.75;
            case "Mid" -> highPriority ? 0.65 : 0.9;
            default -> highPriority ? 0.25 : 0.75;
        };
    }

    private int priorityRank(String priority) {
        if (priority == null) return 2;
        return switch (priority.trim().toLowerCase()) {
            case "high" -> 0;
            case "medium" -> 1;
            default -> 2;
        };
    }

    private Map<String, Object> buildGeminiResponseSchema() {
        return Map.of(
                "type", "OBJECT",
                "properties", Map.of(
                        "sprint_name", Map.of("type", "STRING"),
                        "sprint_goal", Map.of("type", "STRING"),
                        "allocations", Map.of(
                                "type", "ARRAY",
                                "items", Map.of(
                                        "type", "OBJECT",
                                        "properties", Map.of(
                                                "task_id", Map.of("type", "STRING"),
                                                "task_title", Map.of("type", "STRING"),
                                                "assigned_employee_id", Map.of("type", "STRING"),
                                                "assigned_employee_name", Map.of("type", "STRING"),
                                                "estimated_hours", Map.of("type", "NUMBER"),
                                                "allocation_reason", Map.of("type", "STRING")
                                        ),
                                        "required", List.of("task_id", "task_title", "assigned_employee_id", "assigned_employee_name", "estimated_hours", "allocation_reason")
                                )
                        ),
                        "team_utilization", Map.of(
                                "type", "ARRAY",
                                "items", Map.of(
                                        "type", "OBJECT",
                                        "properties", Map.of(
                                                "employee_id", Map.of("type", "STRING"),
                                                "employee_name", Map.of("type", "STRING"),
                                                "allocated_hours", Map.of("type", "NUMBER"),
                                                "max_capacity_hours", Map.of("type", "NUMBER"),
                                                "utilization_percentage", Map.of("type", "INTEGER")
                                        ),
                                        "required", List.of("employee_id", "employee_name", "allocated_hours", "max_capacity_hours", "utilization_percentage")
                                )
                        ),
                        "unassigned_tasks", Map.of(
                                "type", "ARRAY",
                                "items", Map.of(
                                        "type", "OBJECT",
                                        "properties", Map.of(
                                                "task_id", Map.of("type", "STRING"),
                                                "reason", Map.of("type", "STRING")
                                        ),
                                        "required", List.of("task_id", "reason")
                                )
                        ),
                        "risks_and_warnings", Map.of(
                                "type", "ARRAY",
                                "items", Map.of("type", "STRING")
                        )
                ),
                "required", List.of("sprint_name", "sprint_goal", "allocations", "team_utilization", "unassigned_tasks", "risks_and_warnings")
        );
    }

    private Map<String, Object> buildOpenAiJsonSchema() {
        return Map.of(
                "type", "object",
                "additionalProperties", false,
                "properties", Map.of(
                        "sprint_name", Map.of("type", "string"),
                        "sprint_goal", Map.of("type", "string"),
                        "allocations", Map.of(
                                "type", "array",
                                "items", Map.of(
                                        "type", "object",
                                        "additionalProperties", false,
                                        "properties", Map.of(
                                                "task_id", Map.of("type", "string"),
                                                "task_title", Map.of("type", "string"),
                                                "assigned_employee_id", Map.of("type", "string"),
                                                "assigned_employee_name", Map.of("type", "string"),
                                                "estimated_hours", Map.of("type", "number"),
                                                "allocation_reason", Map.of("type", "string")
                                        ),
                                        "required", List.of("task_id", "task_title", "assigned_employee_id", "assigned_employee_name", "estimated_hours", "allocation_reason")
                                )
                        ),
                        "team_utilization", Map.of(
                                "type", "array",
                                "items", Map.of(
                                        "type", "object",
                                        "additionalProperties", false,
                                        "properties", Map.of(
                                                "employee_id", Map.of("type", "string"),
                                                "employee_name", Map.of("type", "string"),
                                                "allocated_hours", Map.of("type", "number"),
                                                "max_capacity_hours", Map.of("type", "number"),
                                                "utilization_percentage", Map.of("type", "integer")
                                        ),
                                        "required", List.of("employee_id", "employee_name", "allocated_hours", "max_capacity_hours", "utilization_percentage")
                                )
                        ),
                        "unassigned_tasks", Map.of(
                                "type", "array",
                                "items", Map.of(
                                        "type", "object",
                                        "additionalProperties", false,
                                        "properties", Map.of(
                                                "task_id", Map.of("type", "string"),
                                                "reason", Map.of("type", "string")
                                        ),
                                        "required", List.of("task_id", "reason")
                                )
                        ),
                        "risks_and_warnings", Map.of(
                                "type", "array",
                                "items", Map.of("type", "string")
                        )
                ),
                "required", List.of("sprint_name", "sprint_goal", "allocations", "team_utilization", "unassigned_tasks", "risks_and_warnings")
        );
    }

    private String toPrettyJson(Object obj) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
