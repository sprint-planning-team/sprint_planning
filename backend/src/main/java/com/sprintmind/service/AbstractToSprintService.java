package com.sprintmind.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.config.AiProperties;
import com.sprintmind.dto.*;
import com.sprintmind.dto.ProjectPlanResponse.*;
import com.sprintmind.entity.Sprint;
import com.sprintmind.entity.TaskAllocation;
import com.sprintmind.repository.SprintRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

/**
 * Abstract-to-Sprint Planning Service.
 * Converts a software project abstract into a complete, structured, multi-sprint
 * Agile development plan with requirements analysis, backlog generation,
 * sprint division, employee allocation, and risk analysis.
 * Does NOT alter the existing AiSprintPlannerService used by /api/sprints/generate.
 */
@Service
public class AbstractToSprintService {

    private static final Logger log = LoggerFactory.getLogger(AbstractToSprintService.class);

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final EmployeeService employeeService;
    private final BacklogService backlogService;
    private final SprintRepository sprintRepository;
    private final HttpClient httpClient;

    public AbstractToSprintService(
            AiProperties properties,
            ObjectMapper objectMapper,
            EmployeeService employeeService,
            BacklogService backlogService,
            SprintRepository sprintRepository
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.employeeService = employeeService;
        this.backlogService = backlogService;
        this.sprintRepository = sprintRepository;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Transactional
    public ProjectPlanResponse generateProjectPlan(ProjectPlanRequest request) {
        List<EmployeeDto> allEmployees = employeeService.findAll();
        List<EmployeeDto> employees = (request.employeeIds() == null || request.employeeIds().isEmpty())
                ? allEmployees
                : allEmployees.stream().filter(e -> request.employeeIds().contains(e.id())).toList();

        if (employees.isEmpty()) {
            throw new IllegalArgumentException("At least one available employee is required for project planning.");
        }

        int totalWeeks = request.totalProjectDurationWeeks() != null ? request.totalProjectDurationWeeks() : 6;
        int sprintWeeks = request.sprintDurationWeeks() != null ? request.sprintDurationWeeks() : 2;
        if (sprintWeeks > totalWeeks) {
            sprintWeeks = totalWeeks;
        }
        double bufferPct = request.bufferPercentage() != null
                ? request.bufferPercentage()
                : properties.getBufferPercentage();
        Map<String, Double> existingWorkload = request.existingWorkloadByEmployee() != null
                ? request.existingWorkloadByEmployee()
                : Map.of();

        String prompt = buildPrompt(
                request.projectName().trim(),
                request.projectAbstract().trim(),
                totalWeeks,
                sprintWeeks,
                bufferPct,
                employees,
                existingWorkload
        );

        String chosen = resolveProvider(request.preferredProvider());
        ProjectPlanResponse plan = null;
        String providerUsed = "heuristic";
        String modelUsed = "abstract-to-sprint-engine-v1";
        String rawResponse = "";

        if ("gemini".equals(chosen)) {
            try {
                rawResponse = stripMarkdownFences(callGemini(prompt));
                plan = parseAndValidate(rawResponse, request, employees, existingWorkload, totalWeeks, sprintWeeks, bufferPct);
                providerUsed = "gemini";
                modelUsed = properties.getGemini().getModel();
            } catch (Exception ex) {
                log.warn("Gemini abstract-to-sprint call failed, falling back to heuristic engine: {}", ex.getMessage());
            }
        } else if ("openai".equals(chosen)) {
            try {
                rawResponse = stripMarkdownFences(callOpenAi(prompt));
                plan = parseAndValidate(rawResponse, request, employees, existingWorkload, totalWeeks, sprintWeeks, bufferPct);
                providerUsed = "openai";
                modelUsed = properties.getOpenai().getModel();
            } catch (Exception ex) {
                log.warn("OpenAI abstract-to-sprint call failed, falling back to heuristic engine: {}", ex.getMessage());
            }
        }

        if (plan == null) {
            plan = runHeuristicPlanner(
                    request.projectName().trim(),
                    request.projectAbstract().trim(),
                    totalWeeks,
                    sprintWeeks,
                    bufferPct,
                    employees,
                    existingWorkload
            );
            rawResponse = toPrettyJson(planWithoutMetadata(plan));
        } else {
            rawResponse = toPrettyJson(planWithoutMetadata(plan));
        }

        List<String> persistedTaskIds = new ArrayList<>();
        List<String> persistedSprintIds = new ArrayList<>();
        boolean persisted = false;

        if (Boolean.TRUE.equals(request.persistToWorkspace())
                && "READY".equalsIgnoreCase(plan.projectOverview().planStatus())) {
            persisted = true;
            persistGeneratedPlan(plan, employees, bufferPct, providerUsed, modelUsed, prompt, rawResponse, persistedTaskIds, persistedSprintIds);
        }

        return plan.withMetadata(new PlanMetadata(
                providerUsed,
                modelUsed,
                persisted,
                persistedTaskIds,
                persistedSprintIds,
                prompt,
                rawResponse
        ));
    }

    public Map<String, Object> getSchemaDescriptor() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("endpoint", "POST /api/projects/plan");
        map.put("supportedEnums", Map.of(
                "planStatus", Arrays.stream(PlanStatus.values()).map(Enum::name).toList(),
                "taskType", Arrays.stream(TaskType.values()).map(Enum::name).toList(),
                "priority", List.of("High", "Medium", "Low"),
                "riskType", Arrays.stream(RiskType.values()).map(Enum::name).toList(),
                "riskSeverity", Arrays.stream(RiskSeverity.values()).map(Enum::name).toList()
        ));
        map.put("requiredTopLevelKeys", List.of(
                "projectOverview",
                "requirementsAnalysis",
                "assumptions",
                "generatedBacklog",
                "sprints",
                "employeeAllocations",
                "unassignedTasks",
                "capacitySummary",
                "riskFlags",
                "overallSummary"
        ));
        map.put("jsonSchema", buildJsonSchema(false));
        return map;
    }

    private String resolveProvider(String preferred) {
        String requested = (preferred != null && !preferred.isBlank())
                ? preferred.toLowerCase()
                : properties.getProvider().toLowerCase();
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
            String projectName,
            String projectAbstract,
            int totalWeeks,
            int sprintWeeks,
            double bufferPct,
            List<EmployeeDto> employees,
            Map<String, Double> existingWorkload
    ) {
        int totalSprints = (int) Math.ceil((double) totalWeeks / sprintWeeks);
        List<Map<String, Object>> empPayload = employees.stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.id());
            m.put("name", e.name());
            m.put("role", e.role());
            m.put("experienceLevel", e.experienceLevel());
            m.put("maxCapacityHoursPerSprint", e.maxCapacityHours());
            m.put("existingWorkloadHours", existingWorkload.getOrDefault(e.id(), 0.0));
            m.put("skills", e.skills().stream().map(SkillEntry::displayLabel).toList());
            return m;
        }).toList();

        String template = """
                You are an expert Agile Project Manager, Software Architect, Technical Lead and Sprint Planning Specialist.
                Convert the following software project abstract into a realistic, structured and executable multi-sprint Agile development plan.

                ## INPUT DATA
                - Project name: {{PROJECT_NAME}}
                - Project abstract: {{PROJECT_ABSTRACT}}
                - Total project duration (weeks): {{TOTAL_WEEKS}}
                - Sprint duration (weeks): {{SPRINT_WEEKS}}
                - Planned sprint count: {{TOTAL_SPRINTS}}
                - Capacity buffer percentage: {{BUFFER_PCT}}%
                - Available employees (with skills, proficiency, experience, max sprint capacity, and existing unfinished workload):
                {{EMPLOYEES_JSON}}

                ## TASK 1: PROJECT REQUIREMENT ANALYSIS
                Identify objectives, functionalRequirements, nonFunctionalRequirements, major modules (name, description, dependencies), userRoles, technicalRequirements, externalIntegrations, and moduleDependencies.
                Do not invent unsupported business requirements. Explicitly record missing information in `assumptions`.

                ## TASK 2: BACKLOG GENERATION
                Generate actionable, non-duplicate tasks covering all identified modules, broken down into small deliverables (<= 16 hrs each).
                Include DEVELOPMENT, TESTING, and INTEGRATION tasks (plus DEVOPS/DOCUMENTATION where relevant).
                Each task must include unique `id`, `module`, `title`, `description`, `taskType` (DEVELOPMENT|TESTING|INTEGRATION|DEVOPS|DOCUMENTATION), `priority` (High|Medium|Low), `requiredSkills`, `estimatedHours`, `storyPoints`, `dependencies`, and `acceptanceCriteria`.

                ## TASK 3: SPRINT DIVISION
                Divide the backlog across up to {{TOTAL_SPRINTS}} sprint(s) of {{SPRINT_WEEKS}} week(s) each:
                - Prioritize High priority items first.
                - Schedule dependencies BEFORE dependent tasks.
                - Distribute workload evenly and reserve buffer capacity ({{BUFFER_PCT}}%) plus testing/integration reserve.
                - Every generated task must belong to either a sprint or `unassignedTasks` with a clear reason.

                ## TASK 4: EMPLOYEE ALLOCATION
                For every scheduled task:
                - Compare `requiredSkills` against employee skills & proficiency and experience level.
                - Check available capacity (accounting for `existingWorkloadHours` in Sprint 1).
                - Use ONLY employee IDs and names from the input JSON. NEVER fabricate employee IDs, names, or skills.
                - Return `skillMatchScore` (0-100), `estimatedAllocatedHours`, `allocationReason`, `flaggedException`, and `exceptionReason`.
                - If no suitable employee exists or capacity is exceeded, place the task in `unassignedTasks` or explicitly set `flaggedException: true`.

                ## TASK 5: RISK ANALYSIS
                Identify significant risks using enum `type`:
                OVER_ALLOCATION | MISSING_SKILL | DEPENDENCY_CONFLICT | UNREALISTIC_ESTIMATE | CAPACITY_VIOLATION | UNASSIGNED_TASK | MISSING_REQUIREMENT
                with `severity` (HIGH|MEDIUM|LOW), `title`, `description`, actionable `mitigation`, and `referenceId`.

                ## TASK 6: STRICT JSON OUTPUT
                Return ONLY valid JSON with NO markdown, NO code fences, and NO text outside JSON.
                Required top-level keys:
                projectOverview, requirementsAnalysis, assumptions, generatedBacklog, sprints, employeeAllocations, unassignedTasks, capacitySummary, riskFlags, overallSummary.
                If the project abstract is too vague to produce a reliable plan, set `projectOverview.planStatus` to "NEEDS_CLARIFICATION" and populate `projectOverview.clarificationQuestions` instead of inventing unsupported requirements.
                """;

        return template
                .replace("{{PROJECT_NAME}}", projectName)
                .replace("{{PROJECT_ABSTRACT}}", projectAbstract)
                .replace("{{TOTAL_WEEKS}}", String.valueOf(totalWeeks))
                .replace("{{SPRINT_WEEKS}}", String.valueOf(sprintWeeks))
                .replace("{{TOTAL_SPRINTS}}", String.valueOf(totalSprints))
                .replace("{{BUFFER_PCT}}", String.format("%.0f", bufferPct))
                .replace("{{EMPLOYEES_JSON}}", toPrettyJson(empPayload));
    }

    private String callGemini(String prompt) throws Exception {
        String endpoint = properties.getGemini().getBaseUrl()
                + "/models/" + properties.getGemini().getModel()
                + ":generateContent?key=" + properties.getGemini().getApiKey();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))));
        body.put("generationConfig", Map.of(
                "temperature", 0.2,
                "responseMimeType", "application/json",
                "responseSchema", buildJsonSchema(true)
        ));

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(90))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("Gemini API returned HTTP " + resp.statusCode() + ": " + resp.body());
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (text.isMissingNode() || text.asText().isBlank()) {
            throw new IllegalStateException("Gemini returned empty response text");
        }
        return text.asText();
    }

    private String callOpenAi(String prompt) throws Exception {
        String endpoint = properties.getOpenai().getBaseUrl() + "/chat/completions";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getOpenai().getModel());
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", "You are an expert Agile Project Manager and Software Architect. Output strictly valid JSON conforming to the schema, with no markdown fences."),
                Map.of("role", "user", "content", prompt)
        ));
        body.put("response_format", Map.of(
                "type", "json_schema",
                "json_schema", Map.of(
                        "name", "abstract_to_sprint_plan",
                        "strict", true,
                        "schema", buildJsonSchema(false)
                )
        ));

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(90))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + properties.getOpenai().getApiKey())
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("OpenAI API returned HTTP " + resp.statusCode() + ": " + resp.body());
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (content.isMissingNode() || content.asText().isBlank()) {
            throw new IllegalStateException("OpenAI returned empty content");
        }
        return content.asText();
    }

    /**
     * Validates LLM output against actual employees, task identifiers, capacity, and enums
     * so fabricated employee IDs or silently dropped tasks can never slip through.
     */
    private ProjectPlanResponse parseAndValidate(
            String rawJson,
            ProjectPlanRequest request,
            List<EmployeeDto> employees,
            Map<String, Double> existingWorkload,
            int totalWeeks,
            int sprintWeeks,
            double bufferPct
    ) throws Exception {
        ProjectPlanResponse parsed = objectMapper.readValue(rawJson, ProjectPlanResponse.class);
        Map<String, EmployeeDto> empMap = new HashMap<>();
        employees.forEach(e -> empMap.put(e.id(), e));

        List<GeneratedTask> backlog = parsed.generatedBacklog() != null ? parsed.generatedBacklog() : List.of();
        Map<String, GeneratedTask> taskMap = new LinkedHashMap<>();
        for (GeneratedTask t : backlog) {
            if (t.id() != null && !t.id().isBlank()) {
                taskMap.put(t.id(), new GeneratedTask(
                        t.id(),
                        safeStr(t.module(), "Core"),
                        safeStr(t.title(), t.id()),
                        safeStr(t.description(), ""),
                        normalizeEnum(t.taskType(), TaskType.class, "DEVELOPMENT"),
                        normalizePriority(t.priority()),
                        t.requiredSkills() != null ? t.requiredSkills() : List.of(),
                        Math.max(1.0, t.estimatedHours()),
                        Math.max(1, t.storyPoints()),
                        t.dependencies() != null ? t.dependencies() : List.of(),
                        t.acceptanceCriteria() != null ? t.acceptanceCriteria() : List.of()
                ));
            }
        }

        List<TaskAssignment> validAllocations = new ArrayList<>();
        Set<String> assignedTaskIds = new HashSet<>();
        Map<String, Double> allocatedByEmp = new HashMap<>();

        if (parsed.employeeAllocations() != null) {
            for (TaskAssignment a : parsed.employeeAllocations()) {
                if (!taskMap.containsKey(a.taskId()) || assignedTaskIds.contains(a.taskId())) continue;
                EmployeeDto realEmp = empMap.get(a.assignedEmployeeId());
                if (realEmp == null) continue; // never allow fabricated employee IDs

                GeneratedTask task = taskMap.get(a.taskId());
                double hrs = a.estimatedAllocatedHours() > 0 ? a.estimatedAllocatedHours() : task.estimatedHours();
                int score = Math.max(0, Math.min(100, a.skillMatchScore()));
                validAllocations.add(new TaskAssignment(
                        task.id(),
                        Math.max(1, a.sprintNumber()),
                        realEmp.id(),
                        realEmp.name(),
                        score,
                        hrs,
                        safeStr(a.allocationReason(), "Assigned based on skill match and capacity."),
                        a.flaggedException() || score < 40,
                        a.exceptionReason() != null ? a.exceptionReason() : (score < 40 ? "Low skill match score." : "")
                ));
                assignedTaskIds.add(task.id());
                allocatedByEmp.merge(realEmp.id(), hrs, Double::sum);
            }
        }

        List<UnassignedEntry> unassigned = new ArrayList<>();
        Set<String> unassignedIds = new HashSet<>();
        if (parsed.unassignedTasks() != null) {
            for (UnassignedEntry u : parsed.unassignedTasks()) {
                if (taskMap.containsKey(u.taskId()) && !assignedTaskIds.contains(u.taskId()) && unassignedIds.add(u.taskId())) {
                    unassigned.add(new UnassignedEntry(u.taskId(), taskMap.get(u.taskId()).title(), u.reason()));
                }
            }
        }
        for (GeneratedTask t : taskMap.values()) {
            if (!assignedTaskIds.contains(t.id()) && unassignedIds.add(t.id())) {
                unassigned.add(new UnassignedEntry(t.id(), t.title(), "Not scheduled to any sprint or valid employee."));
            }
        }

        int totalSprints = (int) Math.ceil((double) totalWeeks / sprintWeeks);
        double totalTeamPerSprint = employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();
        double effectivePerSprint = round1(totalTeamPerSprint * (1.0 - bufferPct / 100.0));
        double totalProjectEffective = round1(effectivePerSprint * totalSprints);
        double totalAllocated = round1(allocatedByEmp.values().stream().mapToDouble(Double::doubleValue).sum());

        List<EmployeeUtilizationSummary> empUtils = employees.stream().map(e -> {
            double existing = round1(existingWorkload.getOrDefault(e.id(), 0.0));
            double alloc = round1(allocatedByEmp.getOrDefault(e.id(), 0.0));
            double maxTotal = e.maxCapacityHours() * Math.max(1, totalSprints);
            int pct = maxTotal > 0 ? (int) Math.round(((alloc + existing) / maxTotal) * 100.0) : 0;
            return new EmployeeUtilizationSummary(e.id(), e.name(), existing, e.maxCapacityHours(), alloc, pct);
        }).toList();

        CapacitySummary capSummary = new CapacitySummary(
                round1(totalTeamPerSprint),
                effectivePerSprint,
                totalProjectEffective,
                totalAllocated,
                bufferPct,
                empUtils
        );

        List<ProjectRisk> risks = new ArrayList<>();
        if (parsed.riskFlags() != null) {
            for (ProjectRisk r : parsed.riskFlags()) {
                risks.add(new ProjectRisk(
                        normalizeEnum(r.type(), RiskType.class, "MISSING_REQUIREMENT"),
                        normalizeEnum(r.severity(), RiskSeverity.class, "MEDIUM"),
                        safeStr(r.title(), "Risk Flag"),
                        safeStr(r.description(), ""),
                        safeStr(r.mitigation(), "Review with team during sprint planning."),
                        safeStr(r.referenceId(), "PROJECT")
                ));
            }
        }

        ProjectOverview overview = parsed.projectOverview() != null
                ? new ProjectOverview(
                        request.projectName(),
                        safeStr(parsed.projectOverview().summary(), ""),
                        totalWeeks,
                        sprintWeeks,
                        parsed.sprints() != null && !parsed.sprints().isEmpty() ? parsed.sprints().size() : totalSprints,
                        bufferPct,
                        normalizeEnum(parsed.projectOverview().planStatus(), PlanStatus.class, "READY"),
                        parsed.projectOverview().clarificationQuestions() != null ? parsed.projectOverview().clarificationQuestions() : List.of()
                )
                : new ProjectOverview(request.projectName(), "", totalWeeks, sprintWeeks, totalSprints, bufferPct, "READY", List.of());

        return new ProjectPlanResponse(
                overview,
                parsed.requirementsAnalysis() != null ? parsed.requirementsAnalysis() : emptyRequirements(),
                parsed.assumptions() != null ? parsed.assumptions() : List.of(),
                new ArrayList<>(taskMap.values()),
                parsed.sprints() != null ? parsed.sprints() : List.of(),
                validAllocations,
                unassigned,
                capSummary,
                risks,
                safeStr(parsed.overallSummary(), "Generated structured project plan from abstract."),
                null
        );
    }

    /**
     * Deterministic multi-sprint Abstract-to-Sprint planner used when no live LLM key is configured.
     */
    private ProjectPlanResponse runHeuristicPlanner(
            String projectName,
            String projectAbstract,
            int totalWeeks,
            int sprintWeeks,
            double bufferPct,
            List<EmployeeDto> employees,
            Map<String, Double> existingWorkload
    ) {
        int totalSprints = (int) Math.ceil((double) totalWeeks / sprintWeeks);
        double totalTeamPerSprint = round1(employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum());
        double effectivePerSprint = round1(totalTeamPerSprint * (1.0 - bufferPct / 100.0));

        // Detect overly vague abstracts and ask for clarification rather than fabricating requirements
        String[] words = projectAbstract.trim().split("\\s+");
        if (projectAbstract.length() < 50 || words.length < 10) {
            ProjectOverview overview = new ProjectOverview(
                    projectName,
                    "The supplied project abstract is too brief or ambiguous to safely derive reliable functional modules, estimates, and sprint allocations.",
                    totalWeeks,
                    sprintWeeks,
                    0,
                    bufferPct,
                    PlanStatus.NEEDS_CLARIFICATION.name(),
                    List.of(
                            "Who are the primary user roles and what core workflows must each role complete?",
                            "Which major features/modules are in scope for the first release (MVP) vs. deferred?",
                            "Are there required external integrations (e.g., payments, SSO/OAuth, email/SMS, third-party APIs)?",
                            "What are the target technology stack, deployment environment, and non-functional constraints (scale, security, compliance)?"
                    )
            );
            List<EmployeeUtilizationSummary> idleUtils = employees.stream().map(e -> {
                double existing = round1(existingWorkload.getOrDefault(e.id(), 0.0));
                int pct = e.maxCapacityHours() > 0 ? (int) Math.round((existing / e.maxCapacityHours()) * 100.0) : 0;
                return new EmployeeUtilizationSummary(e.id(), e.name(), existing, e.maxCapacityHours(), 0.0, pct);
            }).toList();
            return new ProjectPlanResponse(
                    overview,
                    emptyRequirements(),
                    List.of("Insufficient detail in abstract to assume specific domain features or integrations."),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    new CapacitySummary(totalTeamPerSprint, effectivePerSprint, round1(effectivePerSprint * totalSprints), 0.0, bufferPct, idleUtils),
                    List.of(new ProjectRisk(
                            RiskType.MISSING_REQUIREMENT.name(),
                            RiskSeverity.HIGH.name(),
                            "Insufficient Project Abstract",
                            "The abstract contains fewer than 10 descriptive words, so generating backlog estimates would risk inventing unsupported requirements.",
                            "Answer the clarification questions and submit an expanded abstract covering target users, core features, and key integrations.",
                            "ABSTRACT"
                    )),
                    "Clarification required before generating backlog tasks and sprint allocations.",
                    null
            );
        }

        // Analyze abstract keywords to derive real, grounded modules (no random unrelated inventions)
        String lower = projectAbstract.toLowerCase();
        List<ModuleBlueprint> blueprints = new ArrayList<>();
        List<String> objectives = new ArrayList<>();
        List<String> functionalReqs = new ArrayList<>();
        List<String> nonFunctionalReqs = new ArrayList<>(List.of(
                "Responsive, accessible web interface across desktop and mobile viewports",
                "Automated unit, integration, and end-to-end test coverage for critical user flows",
                "Structured logging, input validation, and graceful error handling"
        ));
        Set<String> userRoles = new LinkedHashSet<>(List.of("End User", "Administrator"));
        Set<String> techReqs = new LinkedHashSet<>(List.of("REST API Backend", "Relational Database (PostgreSQL)", "React Web Frontend"));
        Set<String> integrations = new LinkedHashSet<>();
        List<String> assumptions = new ArrayList<>();

        // Always start with Core Architecture & Data Model
        blueprints.add(new ModuleBlueprint("Core Architecture & Data Model",
                "Set up repository structure, database schema, API contracts, and base UI shell.",
                List.of(),
                List.of("Java", "Spring Boot", "PostgreSQL"),
                List.of("React", "TypeScript"),
                false, true, false));
        objectives.add("Deliver a working, tested MVP for " + projectName + " within " + totalWeeks + " weeks.");

        if (containsAny(lower, "auth", "login", "sso", "oauth", "rbac", "user", "role", "account", "jwt", "security")) {
            blueprints.add(new ModuleBlueprint("Authentication & Role Access",
                    "User registration, login, session/JWT management, and role-based access control.",
                    List.of("Core Architecture & Data Model"),
                    List.of("Java", "Spring Boot", "REST API"),
                    List.of("React", "TypeScript"),
                    true, true, false));
            functionalReqs.add("Users can authenticate securely and access features governed by their assigned role.");
            nonFunctionalReqs.add("Passwords hashed with bcrypt/Argon2 and JWT tokens rotated securely.");
            integrations.add("OAuth2 / SSO Identity Provider (if external login is required)");
        }

        if (containsAny(lower, "payment", "billing", "invoice", "stripe", "checkout", "subscription", "order", "cart", "commerce")) {
            blueprints.add(new ModuleBlueprint("Payments & Billing",
                    "Checkout workflow, payment intent processing, and idempotent webhook handling.",
                    List.of("Core Architecture & Data Model"),
                    List.of("Java", "PostgreSQL", "REST API"),
                    List.of("React", "Tailwind CSS"),
                    true, true, true));
            functionalReqs.add("Users can complete payment transactions with auditable order/billing status.");
            integrations.add("Payment Gateway (e.g., Stripe API & Webhooks)");
        }

        if (containsAny(lower, "dashboard", "analytic", "report", "metric", "chart", "insight", "tracking", "monitor", "kpi")) {
            blueprints.add(new ModuleBlueprint("Analytics & Reporting Dashboard",
                    "Interactive KPI cards, filterable reporting views, and aggregation endpoints.",
                    List.of("Core Architecture & Data Model"),
                    List.of("PostgreSQL", "REST API"),
                    List.of("React", "TypeScript", "Tailwind CSS"),
                    false, true, false));
            functionalReqs.add("Stakeholders can inspect real-time metrics, filter data ranges, and track operational KPIs.");
        }

        if (containsAny(lower, "notif", "email", "sms", "slack", "alert", "reminder", "message", "chat")) {
            blueprints.add(new ModuleBlueprint("Notifications & Alerts",
                    "Event-driven notification triggers, delivery preferences, and status logging.",
                    List.of("Core Architecture & Data Model"),
                    List.of("Node.js", "REST API"),
                    List.of("React", "JavaScript"),
                    false, true, true));
            functionalReqs.add("System sends timely alerts and respects user notification preferences.");
            integrations.add("Email/SMS/Messaging Provider (e.g., SMTP / SendGrid / Slack Webhook)");
        }

        if (containsAny(lower, "ai", "llm", "ml", "recommend", "chatbot", "predict", "nlp", "summar", "generat", "smart")) {
            blueprints.add(new ModuleBlueprint("AI Integration Service",
                    "Prompt orchestration, structured JSON schema parsing, validation, and fallback handling.",
                    List.of("Core Architecture & Data Model"),
                    List.of("Java", "Spring Boot", "REST API"),
                    List.of("React", "TypeScript"),
                    false, true, true));
            functionalReqs.add("System leverages AI services with strict schema validation and graceful fallbacks.");
            integrations.add("LLM API (Gemini / OpenAI Structured Outputs)");
            techReqs.add("Structured JSON Schema Validation");
        }

        if (containsAny(lower, "upload", "import", "export", "csv", "pdf", "file", "document", "bulk")) {
            blueprints.add(new ModuleBlueprint("File Import & Export",
                    "Validated CSV/JSON upload pipelines and downloadable report exports.",
                    List.of("Core Architecture & Data Model"),
                    List.of("Java", "REST API"),
                    List.of("React", "Tailwind CSS"),
                    false, true, false));
            functionalReqs.add("Users can import structured records and export data snapshots cleanly.");
        }

        if (containsAny(lower, "search", "filter", "catalog", "inventory", "booking", "schedule", "workflow", "task", "crud", "manage")) {
            blueprints.add(new ModuleBlueprint("Core Domain Workflows",
                    "Primary CRUD workflows, search/filtering, and business rule validations described in the abstract.",
                    List.of("Core Architecture & Data Model"),
                    List.of("Java", "Spring Boot", "PostgreSQL"),
                    List.of("React", "Tailwind CSS"),
                    false, true, false));
            functionalReqs.add("Users can create, search, update, and manage primary domain entities end-to-end.");
        }

        if (blueprints.size() == 1) {
            // Ensure even a generic domain abstract gets a balanced primary feature module
            blueprints.add(new ModuleBlueprint("Primary Business Workflows",
                    "Core backend APIs and responsive user interface fulfilling the project abstract.",
                    List.of("Core Architecture & Data Model"),
                    List.of("Java", "Spring Boot", "REST API"),
                    List.of("React", "Tailwind CSS"),
                    false, true, false));
            functionalReqs.add("Deliver the primary user-facing workflows described in the project abstract.");
            assumptions.add("Specific domain entity fields were inferred at a high level because the abstract did not list a data dictionary.");
        }

        // Always include Release & Deployment Readiness
        blueprints.add(new ModuleBlueprint("CI/CD & Production Readiness",
                "Containerization, automated pipeline checks, environment configuration, and release smoke tests.",
                List.of(blueprints.get(0).name),
                List.of("Docker", "CI/CD", "Kubernetes"),
                List.of(),
                false, false, true));
        techReqs.add("Containerized Deployment (Docker / CI/CD)");

        if (containsAny(lower, "doctor", "patient", "clinic", "hospital", "health")) {
            userRoles.add("Patient");
            userRoles.add("Doctor / Clinician");
        }
        if (containsAny(lower, "student", "teacher", "course", "learn", "quiz")) {
            userRoles.add("Student");
            userRoles.add("Instructor");
        }
        if (containsAny(lower, "seller", "buyer", "vendor", "customer", "shop")) {
            userRoles.add("Customer");
            userRoles.add("Vendor / Operator");
        }

        if (integrations.isEmpty()) {
            assumptions.add("No third-party integrations were explicitly named in the abstract; external adapters remain stubbed.");
        }
        assumptions.add(String.format("Planning assumes %d sprint(s) of %d week(s) each with a %.0f%% capacity buffer.", totalSprints, sprintWeeks, bufferPct));
        assumptions.add("Existing unfinished workload provided in the request is deducted from Sprint 1 available capacity.");

        // Build actionable, granular Backlog Tasks (DEV + TESTING + INTEGRATION)
        List<GeneratedTask> backlog = new ArrayList<>();
        Map<String, String> modulePrimaryTaskId = new HashMap<>();
        int seq = 1;

        List<ModuleDefinition> moduleDefs = new ArrayList<>();
        List<String> moduleDepStrings = new ArrayList<>();

        for (ModuleBlueprint bp : blueprints) {
            moduleDefs.add(new ModuleDefinition(bp.name, bp.description, bp.dependsOn));
            for (String dep : bp.dependsOn) {
                moduleDepStrings.add(bp.name + " depends on " + dep);
            }

            List<String> devDeps = new ArrayList<>();
            for (String depMod : bp.dependsOn) {
                if (modulePrimaryTaskId.containsKey(depMod)) {
                    devDeps.add(modulePrimaryTaskId.get(depMod));
                }
            }

            boolean isDevOps = bp.name.contains("CI/CD");
            String apiTaskId = String.format("PRJ-%02d", seq++);
            backlog.add(new GeneratedTask(
                    apiTaskId,
                    bp.name,
                    isDevOps ? "Configure Docker & CI/CD Pipeline" : bp.name + " — Backend API & Data Layer",
                    bp.description + (isDevOps ? " Include automated build, test, and container image publishing." : " Implement REST endpoints, validation, and database persistence."),
                    isDevOps ? TaskType.DEVOPS.name() : TaskType.DEVELOPMENT.name(),
                    bp.highPriority || bp.name.contains("Core") ? "High" : "Medium",
                    bp.backendSkills,
                    isDevOps ? 10.0 : (bp.highPriority ? 12.0 : 10.0),
                    bp.highPriority ? 5 : 3,
                    devDeps,
                    List.of(
                            "Endpoint/pipeline builds cleanly with zero critical errors",
                            "Input validation and structured error responses implemented",
                            "Unit tests cover core business rules"
                    )
            ));
            modulePrimaryTaskId.put(bp.name, apiTaskId);

            if (!bp.frontendSkills.isEmpty()) {
                String uiTaskId = String.format("PRJ-%02d", seq++);
                backlog.add(new GeneratedTask(
                        uiTaskId,
                        bp.name,
                        bp.name + " — Frontend UI & State Integration",
                        "Build responsive React UI screens, forms, and API state handling for " + bp.name + ".",
                        TaskType.DEVELOPMENT.name(),
                        bp.highPriority ? "High" : "Medium",
                        bp.frontendSkills,
                        bp.highPriority ? 10.0 : 8.0,
                        bp.highPriority ? 5 : 3,
                        List.of(apiTaskId),
                        List.of(
                                "Responsive layout verified on desktop and mobile viewports",
                                "Loading, empty, and error states handled cleanly",
                                "Connected to backend API contract"
                        )
                ));

                if (bp.needsIntegration) {
                    String intId = String.format("PRJ-%02d", seq++);
                    backlog.add(new GeneratedTask(
                            intId,
                            bp.name,
                            bp.name + " — External Integration & Contract Check",
                            "Wire adapter layer, retries, timeout handling, and integration verification for " + bp.name + ".",
                            TaskType.INTEGRATION.name(),
                            "Medium",
                            List.of("REST API", "API Testing"),
                            6.0,
                            2,
                            List.of(apiTaskId, uiTaskId),
                            List.of(
                                    "Adapter handles timeout and failure retries safely",
                                    "Contract tests pass against staging/mock provider"
                            )
                    ));
                }
            }

            if (bp.needsTesting) {
                String testId = String.format("PRJ-%02d", seq++);
                backlog.add(new GeneratedTask(
                        testId,
                        bp.name,
                        bp.name + " — Automated QA & E2E Tests",
                        "Author Playwright/API regression tests verifying critical happy-path and edge cases for " + bp.name + ".",
                        TaskType.TESTING.name(),
                        bp.highPriority ? "High" : "Medium",
                        List.of("Playwright", "API Testing"),
                        6.0,
                        2,
                        List.of(apiTaskId),
                        List.of(
                                "Happy-path and negative validation scenarios automated",
                                "All new tests pass reliably in CI"
                        )
                ));
            }
        }

        // Schedule tasks into Sprints respecting dependencies, buffer %, and employee existing workload
        Map<String, GeneratedTask> taskMap = new LinkedHashMap<>();
        backlog.forEach(t -> taskMap.put(t.id(), t));

        // Build per-sprint remaining capacity per employee
        List<Map<String, Double>> empRemBySprint = new ArrayList<>();
        for (int sp = 0; sp < totalSprints; sp++) {
            Map<String, Double> rem = new HashMap<>();
            for (EmployeeDto emp : employees) {
                double existing = sp == 0 ? existingWorkload.getOrDefault(emp.id(), 0.0) : 0.0;
                double usable = Math.max(0.0, emp.maxCapacityHours() - existing);
                rem.put(emp.id(), usable);
            }
            empRemBySprint.add(rem);
        }

        List<List<String>> sprintTaskIds = new ArrayList<>();
        double[] sprintAllocated = new double[totalSprints];
        double[] sprintReserve = new double[totalSprints];
        int[] sprintPoints = new int[totalSprints];
        for (int i = 0; i < totalSprints; i++) sprintTaskIds.add(new ArrayList<>());

        Map<String, Integer> scheduledSprint = new HashMap<>();
        List<TaskAssignment> allocations = new ArrayList<>();
        List<UnassignedEntry> unassigned = new ArrayList<>();
        List<ProjectRisk> risks = new ArrayList<>();
        Map<String, Double> totalAllocatedByEmp = new HashMap<>();
        Set<String> reportedMissingSkills = new HashSet<>();

        // Order: topological-friendly (fewer deps first, Core first, High priority first)
        List<GeneratedTask> ordered = topologicalSort(backlog);

        for (GeneratedTask task : ordered) {
            int earliestSprint = 0;
            boolean depUnscheduled = false;
            for (String dep : task.dependencies()) {
                if (!scheduledSprint.containsKey(dep)) {
                    depUnscheduled = true;
                } else {
                    earliestSprint = Math.max(earliestSprint, scheduledSprint.get(dep));
                }
            }

            if (depUnscheduled) {
                unassigned.add(new UnassignedEntry(task.id(), task.title(),
                        "Blocked by an unscheduled prerequisite task: " + String.join(", ", task.dependencies())));
                risks.add(new ProjectRisk(
                        RiskType.DEPENDENCY_CONFLICT.name(),
                        RiskSeverity.HIGH.name(),
                        "Dependency Blocked: " + task.id(),
                        task.title() + " depends on task(s) that could not be scheduled.",
                        "Increase project duration or team capacity so prerequisites fit in earlier sprints.",
                        task.id()
                ));
                continue;
            }

            int chosenSprint = -1;
            EmployeeDto chosenEmp = null;
            MatchResult chosenMatch = null;
            boolean isException = false;
            String exceptionReason = "";

            for (int sp = earliestSprint; sp < totalSprints; sp++) {
                double spExisting = (sp == 0)
                        ? employees.stream().mapToDouble(e -> existingWorkload.getOrDefault(e.id(), 0.0)).sum()
                        : 0.0;
                double spEffectiveCap = Math.max(0.0, effectivePerSprint - spExisting);
                if (sprintAllocated[sp] + task.estimatedHours() > spEffectiveCap + 0.01) {
                    continue;
                }

                Map<String, Double> remMap = empRemBySprint.get(sp);
                EmployeeDto best = null;
                MatchResult bestMatch = null;
                double bestScore = Double.NEGATIVE_INFINITY;
                for (EmployeeDto emp : employees) {
                    double rem = remMap.getOrDefault(emp.id(), 0.0);
                    if (rem < task.estimatedHours() - 0.01) continue;
                    // Respect buffer per employee gently first
                    MatchResult mr = scoreEmployee(emp, task.requiredSkills(), task.priority());
                    double expFit = experienceScore(emp.experienceLevel(), task.priority());
                    double capRatio = emp.maxCapacityHours() > 0 ? rem / emp.maxCapacityHours() : 0;
                    double composite = (mr.score * 0.65) + (expFit * 20.0) + (capRatio * 15.0);
                    if (composite > bestScore) {
                        bestScore = composite;
                        best = emp;
                        bestMatch = mr;
                    }
                }
                if (best != null) {
                    chosenSprint = sp;
                    chosenEmp = best;
                    chosenMatch = bestMatch;
                    break;
                }
            }

            if (chosenEmp == null) {
                unassigned.add(new UnassignedEntry(task.id(), task.title(),
                        String.format("Insufficient buffered capacity across %d sprint(s) for %.1fh task requiring [%s].",
                                totalSprints, task.estimatedHours(), String.join(", ", task.requiredSkills()))));
                risks.add(new ProjectRisk(
                        RiskType.UNASSIGNED_TASK.name(),
                        "High".equalsIgnoreCase(task.priority()) ? RiskSeverity.HIGH.name() : RiskSeverity.MEDIUM.name(),
                        "Unassigned Task: " + task.id(),
                        task.title() + " could not fit within available team capacity and buffer.",
                        "Extend project timeline by 1 sprint, trim scope, or add an engineer with " + String.join("/", task.requiredSkills()) + " skills.",
                        task.id()
                ));
                continue;
            }

            if (chosenMatch.score < 45) {
                isException = true;
                exceptionReason = "Partial skill match (" + chosenMatch.score + "%). No team member had full coverage for " + task.requiredSkills();
                if (reportedMissingSkills.add(String.join(",", task.requiredSkills()))) {
                    risks.add(new ProjectRisk(
                            RiskType.MISSING_SKILL.name(),
                            RiskSeverity.MEDIUM.name(),
                            "Skill Gap for " + task.id(),
                            exceptionReason,
                            "Arrange pair programming, specialist code review, or targeted upskilling.",
                            task.id()
                    ));
                }
            }

            double before = empRemBySprint.get(chosenSprint).get(chosenEmp.id());
            double after = round1(Math.max(0.0, before - task.estimatedHours()));
            empRemBySprint.get(chosenSprint).put(chosenEmp.id(), after);

            sprintTaskIds.get(chosenSprint).add(task.id());
            sprintAllocated[chosenSprint] = round1(sprintAllocated[chosenSprint] + task.estimatedHours());
            sprintPoints[chosenSprint] += task.storyPoints();
            if (TaskType.TESTING.name().equals(task.taskType()) || TaskType.INTEGRATION.name().equals(task.taskType())) {
                sprintReserve[chosenSprint] = round1(sprintReserve[chosenSprint] + task.estimatedHours());
            }

            scheduledSprint.put(task.id(), chosenSprint);
            totalAllocatedByEmp.merge(chosenEmp.id(), task.estimatedHours(), Double::sum);

            allocations.add(new TaskAssignment(
                    task.id(),
                    chosenSprint + 1,
                    chosenEmp.id(),
                    chosenEmp.name(),
                    chosenMatch.score,
                    task.estimatedHours(),
                    String.format("Assigned to %s (%s %s) in Sprint %d — %s; had %.1fh available capacity (%.1fh remaining).",
                            chosenEmp.name(), chosenEmp.experienceLevel(), chosenEmp.role(),
                            chosenSprint + 1, chosenMatch.explanation, before, after),
                    isException,
                    exceptionReason
            ));
        }

        // Construct Sprint Summaries
        List<PlannedSprint> plannedSprints = new ArrayList<>();
        for (int sp = 0; sp < totalSprints; sp++) {
            double spExisting = (sp == 0)
                    ? employees.stream().mapToDouble(e -> existingWorkload.getOrDefault(e.id(), 0.0)).sum()
                    : 0.0;
            double spEff = round1(Math.max(0.0, effectivePerSprint - spExisting));
            String goal = buildSprintGoal(sp + 1, sprintTaskIds.get(sp), taskMap);
            plannedSprints.add(new PlannedSprint(
                    sp + 1,
                    String.format("SPR-P%02d", sp + 1),
                    String.format("%s — Sprint %d", projectName, sp + 1),
                    goal,
                    sprintWeeks,
                    sprintTaskIds.get(sp),
                    sprintAllocated[sp],
                    spEff,
                    sprintReserve[sp],
                    sprintPoints[sp]
            ));
        }

        // Check existing workload / potential overload risks
        for (EmployeeDto emp : employees) {
            double existing = existingWorkload.getOrDefault(emp.id(), 0.0);
            if (existing > emp.maxCapacityHours() * 0.6) {
                risks.add(new ProjectRisk(
                        RiskType.OVER_ALLOCATION.name(),
                        RiskSeverity.HIGH.name(),
                        emp.name() + " has heavy existing workload",
                        String.format("%.1f/%.1f hrs already committed in Sprint 1, sharply limiting availability.", existing, emp.maxCapacityHours()),
                        "Defer existing maintenance items or rebalance Sprint 1 tasks to other engineers.",
                        emp.id()
                ));
            }
        }

        double totalAllocated = round1(totalAllocatedByEmp.values().stream().mapToDouble(Double::doubleValue).sum());
        double totalProjectEffective = round1(effectivePerSprint * totalSprints);

        List<EmployeeUtilizationSummary> empUtils = employees.stream().map(e -> {
            double existing = round1(existingWorkload.getOrDefault(e.id(), 0.0));
            double alloc = round1(totalAllocatedByEmp.getOrDefault(e.id(), 0.0));
            double maxTotal = e.maxCapacityHours() * totalSprints;
            int pct = maxTotal > 0 ? (int) Math.round(((alloc + existing) / maxTotal) * 100.0) : 0;
            return new EmployeeUtilizationSummary(e.id(), e.name(), existing, e.maxCapacityHours(), alloc, pct);
        }).toList();

        if (!unassigned.isEmpty()) {
            risks.add(new ProjectRisk(
                    RiskType.UNREALISTIC_ESTIMATE.name(),
                    RiskSeverity.MEDIUM.name(),
                    "Timeline Pressure Detected",
                    String.format("%d of %d generated tasks did not fit within %d week(s) (%d sprints) at %.0f%% buffer.",
                            unassigned.size(), backlog.size(), totalWeeks, totalSprints, bufferPct),
                    "Extend project duration or prioritize a smaller MVP scope for the initial release.",
                    "TIMELINE"
            ));
        }

        ProjectOverview overview = new ProjectOverview(
                projectName,
                String.format("Derived %d modules and %d granular tasks (dev, testing, integration, DevOps) across %d sprint(s).",
                        moduleDefs.size(), backlog.size(), totalSprints),
                totalWeeks,
                sprintWeeks,
                totalSprints,
                bufferPct,
                PlanStatus.READY.name(),
                List.of()
        );

        RequirementsAnalysis reqs = new RequirementsAnalysis(
                objectives,
                functionalReqs,
                nonFunctionalReqs,
                moduleDefs,
                new ArrayList<>(userRoles),
                new ArrayList<>(techReqs),
                new ArrayList<>(integrations),
                moduleDepStrings
        );

        String overallSummary = String.format(
                "Generated %d tasks (%d assigned across %d sprint(s), %d unassigned) totaling %.1f / %.1f effective project hours with %d risk flag(s).",
                backlog.size(),
                allocations.size(),
                totalSprints,
                unassigned.size(),
                totalAllocated,
                totalProjectEffective,
                risks.size()
        );

        return new ProjectPlanResponse(
                overview,
                reqs,
                assumptions,
                backlog,
                plannedSprints,
                allocations,
                unassigned,
                new CapacitySummary(totalTeamPerSprint, effectivePerSprint, totalProjectEffective, totalAllocated, bufferPct, empUtils),
                risks,
                overallSummary,
                null
        );
    }

    private void persistGeneratedPlan(
            ProjectPlanResponse plan,
            List<EmployeeDto> employees,
            double bufferPct,
            String providerUsed,
            String modelUsed,
            String prompt,
            String rawResponse,
            List<String> persistedTaskIds,
            List<String> persistedSprintIds
    ) {
        Map<String, GeneratedTask> taskMap = new HashMap<>();
        for (GeneratedTask t : plan.generatedBacklog()) {
            backlogService.upsert(new BacklogItemDto(
                    t.id(),
                    t.title(),
                    t.description(),
                    t.priority(),
                    t.requiredSkills(),
                    t.estimatedHours(),
                    t.storyPoints(),
                    t.dependencies(),
                    "PLANNED"
            ));
            taskMap.put(t.id(), t);
            persistedTaskIds.add(t.id());
        }

        Map<String, TaskAssignment> allocByTask = new HashMap<>();
        plan.employeeAllocations().forEach(a -> allocByTask.put(a.taskId(), a));
        double totalTeamCap = employees.stream().mapToDouble(EmployeeDto::maxCapacityHours).sum();

        for (PlannedSprint ps : plan.sprints()) {
            String sprintId = "SPR-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            Sprint sprint = new Sprint();
            sprint.setId(sprintId);
            sprint.setName(ps.sprintName());
            sprint.setGoal(ps.sprintGoal());
            sprint.setDurationWeeks(ps.durationWeeks());
            sprint.setBufferPercentage(bufferPct);
            sprint.setTotalTeamCapacity(totalTeamCap);
            sprint.setEffectiveCapacity(ps.effectiveCapacityHours());
            sprint.setTotalAllocatedHours(ps.totalAllocatedHours());
            sprint.setTotalStoryPoints(ps.totalStoryPoints());
            sprint.setAiProviderUsed(providerUsed);
            sprint.setAiModelUsed(modelUsed);
            sprint.setAiSummary(plan.overallSummary());
            sprint.setRawPrompt(prompt);
            sprint.setRawAiResponse(rawResponse);
            sprint.setSelectedEmployeeIdsJson(toJson(employees.stream().map(EmployeeDto::id).toList()));
            sprint.setUnassignedTasksJson(toJson(plan.unassignedTasks().stream().map(UnassignedEntry::taskId).toList()));

            List<RiskFlagDto> convertedFlags = plan.riskFlags().stream()
                    .map(r -> new RiskFlagDto(r.type(), r.severity(), r.title(), r.description() + " Mitigation: " + r.mitigation(), r.referenceId()))
                    .toList();
            sprint.setRiskFlagsJson(toJson(convertedFlags));

            List<TaskAllocation> allocEntities = new ArrayList<>();
            for (String taskId : ps.taskIds()) {
                TaskAssignment ta = allocByTask.get(taskId);
                GeneratedTask gt = taskMap.get(taskId);
                if (ta == null || gt == null) continue;
                TaskAllocation entity = new TaskAllocation();
                entity.setId("ALC-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
                entity.setSprint(sprint);
                entity.setBacklogItemId(taskId);
                entity.setAssignedEmployeeId(ta.assignedEmployeeId());
                entity.setEstimatedHours(ta.estimatedAllocatedHours());
                entity.setStoryPoints(gt.storyPoints());
                entity.setAllocationReason(ta.allocationReason());
                entity.setSkillMatchScore(ta.skillMatchScore());
                entity.setStatus("TODO");
                entity.setManuallyOverridden(false);
                allocEntities.add(entity);
            }
            sprint.setAllocations(allocEntities);
            sprintRepository.save(sprint);
            persistedSprintIds.add(sprintId);
        }
    }

    private List<GeneratedTask> topologicalSort(List<GeneratedTask> tasks) {
        Map<String, GeneratedTask> map = new LinkedHashMap<>();
        tasks.forEach(t -> map.put(t.id(), t));
        List<GeneratedTask> result = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Set<String> visiting = new HashSet<>();

        for (GeneratedTask t : tasks) {
            visit(t, map, visited, visiting, result);
        }
        return result;
    }

    private void visit(GeneratedTask t, Map<String, GeneratedTask> map, Set<String> visited, Set<String> visiting, List<GeneratedTask> out) {
        if (visited.contains(t.id()) || visiting.contains(t.id())) return;
        visiting.add(t.id());
        if (t.dependencies() != null) {
            for (String dep : t.dependencies()) {
                GeneratedTask depTask = map.get(dep);
                if (depTask != null) visit(depTask, map, visited, visiting, out);
            }
        }
        visiting.remove(t.id());
        visited.add(t.id());
        out.add(t);
    }

    private String buildSprintGoal(int sprintNum, List<String> taskIds, Map<String, GeneratedTask> taskMap) {
        Set<String> mods = new LinkedHashSet<>();
        for (String id : taskIds) {
            GeneratedTask t = taskMap.get(id);
            if (t != null && t.module() != null) mods.add(t.module());
        }
        if (mods.isEmpty()) return "Reserve capacity / buffer sprint (no tasks scheduled).";
        List<String> top = new ArrayList<>(mods);
        if (top.size() > 2) top = top.subList(0, 2);
        return "Sprint " + sprintNum + ": deliver and verify " + String.join(" and ", top) + " milestones.";
    }

    private record ModuleBlueprint(
            String name,
            String description,
            List<String> dependsOn,
            List<String> backendSkills,
            List<String> frontendSkills,
            boolean highPriority,
            boolean needsTesting,
            boolean needsIntegration
    ) {}

    private record MatchResult(int score, String explanation) {}

    private MatchResult scoreEmployee(EmployeeDto emp, List<String> required, String priority) {
        if (required == null || required.isEmpty()) {
            return new MatchResult(70, "aligned with " + emp.role() + " responsibilities");
        }
        double earned = 0.0;
        List<String> matched = new ArrayList<>();
        for (String req : required) {
            String rn = req.trim().toLowerCase();
            SkillEntry hit = null;
            for (SkillEntry s : emp.skills()) {
                String sn = s.name().trim().toLowerCase();
                if (sn.equals(rn) || sn.contains(rn) || rn.contains(sn)) {
                    hit = s;
                    break;
                }
            }
            if (hit != null) {
                earned += switch (hit.level().trim().toLowerCase()) {
                    case "expert" -> 3.0;
                    case "intermediate" -> 2.0;
                    default -> 1.2;
                };
                matched.add(hit.level() + " " + hit.name());
            } else if (emp.role().toLowerCase().contains(rn)) {
                earned += 1.0;
                matched.add("role alignment (" + req + ")");
            }
        }
        int score = (int) Math.round(Math.min(100.0, (earned / (required.size() * 3.0)) * 100.0));
        if (matched.isEmpty()) {
            return new MatchResult(Math.max(15, score), "available as " + emp.role() + " (flagged partial skill match)");
        }
        return new MatchResult(score, "matched " + String.join(", ", matched));
    }

    private double experienceScore(String level, String priority) {
        boolean high = "High".equalsIgnoreCase(priority);
        return switch (level == null ? "Mid" : level) {
            case "Senior" -> high ? 1.0 : 0.75;
            case "Mid" -> high ? 0.65 : 0.9;
            default -> high ? 0.25 : 0.75;
        };
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private RequirementsAnalysis emptyRequirements() {
        return new RequirementsAnalysis(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private String normalizePriority(String value) {
        if (value == null) return "Medium";
        String l = value.trim().toLowerCase();
        if (l.startsWith("hi")) return "High";
        if (l.startsWith("lo")) return "Low";
        return "Medium";
    }

    private <E extends Enum<E>> String normalizeEnum(String val, Class<E> enumClass, String fallback) {
        if (val == null || val.isBlank()) return fallback;
        String candidate = val.trim().toUpperCase().replace(' ', '_').replace('-', '_');
        for (E constant : enumClass.getEnumConstants()) {
            if (constant.name().equals(candidate)) return constant.name();
        }
        return fallback;
    }

    private String safeStr(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val.trim() : fallback;
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private String stripMarkdownFences(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            if (nl >= 0) t = t.substring(nl + 1);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    private Map<String, Object> planWithoutMetadata(ProjectPlanResponse plan) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("projectOverview", plan.projectOverview());
        m.put("requirementsAnalysis", plan.requirementsAnalysis());
        m.put("assumptions", plan.assumptions());
        m.put("generatedBacklog", plan.generatedBacklog());
        m.put("sprints", plan.sprints());
        m.put("employeeAllocations", plan.employeeAllocations());
        m.put("unassignedTasks", plan.unassignedTasks());
        m.put("capacitySummary", plan.capacitySummary());
        m.put("riskFlags", plan.riskFlags());
        m.put("overallSummary", plan.overallSummary());
        return m;
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }

    private String toPrettyJson(Object obj) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }

    private Map<String, Object> buildJsonSchema(boolean geminiStyle) {
        String objType = geminiStyle ? "OBJECT" : "object";
        String arrType = geminiStyle ? "ARRAY" : "array";
        String strType = geminiStyle ? "STRING" : "string";
        String numType = geminiStyle ? "NUMBER" : "number";
        String intType = geminiStyle ? "INTEGER" : "integer";
        String boolType = geminiStyle ? "BOOLEAN" : "boolean";

        Map<String, Object> props = new LinkedHashMap<>();
        props.put("projectOverview", schemaObj(objType, geminiStyle, Map.of(
                "projectName", Map.of("type", strType),
                "summary", Map.of("type", strType),
                "totalDurationWeeks", Map.of("type", intType),
                "sprintDurationWeeks", Map.of("type", intType),
                "totalSprints", Map.of("type", intType),
                "bufferPercentage", Map.of("type", numType),
                "planStatus", Map.of("type", strType, "enum", List.of("READY", "NEEDS_CLARIFICATION")),
                "clarificationQuestions", Map.of("type", arrType, "items", Map.of("type", strType))
        )));

        props.put("requirementsAnalysis", schemaObj(objType, geminiStyle, Map.of(
                "objectives", Map.of("type", arrType, "items", Map.of("type", strType)),
                "functionalRequirements", Map.of("type", arrType, "items", Map.of("type", strType)),
                "nonFunctionalRequirements", Map.of("type", arrType, "items", Map.of("type", strType)),
                "modules", Map.of("type", arrType, "items", schemaObj(objType, geminiStyle, Map.of(
                        "name", Map.of("type", strType),
                        "description", Map.of("type", strType),
                        "dependencies", Map.of("type", arrType, "items", Map.of("type", strType))
                ))),
                "userRoles", Map.of("type", arrType, "items", Map.of("type", strType)),
                "technicalRequirements", Map.of("type", arrType, "items", Map.of("type", strType)),
                "externalIntegrations", Map.of("type", arrType, "items", Map.of("type", strType)),
                "moduleDependencies", Map.of("type", arrType, "items", Map.of("type", strType))
        )));

        props.put("assumptions", Map.of("type", arrType, "items", Map.of("type", strType)));

        props.put("generatedBacklog", Map.of("type", arrType, "items", schemaObj(objType, geminiStyle, new LinkedHashMap<>(Map.ofEntries(
                Map.entry("id", Map.of("type", strType)),
                Map.entry("module", Map.of("type", strType)),
                Map.entry("title", Map.of("type", strType)),
                Map.entry("description", Map.of("type", strType)),
                Map.entry("taskType", Map.of("type", strType, "enum", List.of("DEVELOPMENT", "TESTING", "INTEGRATION", "DEVOPS", "DOCUMENTATION"))),
                Map.entry("priority", Map.of("type", strType, "enum", List.of("High", "Medium", "Low"))),
                Map.entry("requiredSkills", Map.of("type", arrType, "items", Map.of("type", strType))),
                Map.entry("estimatedHours", Map.of("type", numType)),
                Map.entry("storyPoints", Map.of("type", intType)),
                Map.entry("dependencies", Map.of("type", arrType, "items", Map.of("type", strType))),
                Map.entry("acceptanceCriteria", Map.of("type", arrType, "items", Map.of("type", strType)))
        )))));

        props.put("sprints", Map.of("type", arrType, "items", schemaObj(objType, geminiStyle, Map.of(
                "sprintNumber", Map.of("type", intType),
                "sprintId", Map.of("type", strType),
                "sprintName", Map.of("type", strType),
                "sprintGoal", Map.of("type", strType),
                "durationWeeks", Map.of("type", intType),
                "taskIds", Map.of("type", arrType, "items", Map.of("type", strType)),
                "totalAllocatedHours", Map.of("type", numType),
                "effectiveCapacityHours", Map.of("type", numType),
                "testingAndIntegrationReserveHours", Map.of("type", numType),
                "totalStoryPoints", Map.of("type", intType)
        ))));

        props.put("employeeAllocations", Map.of("type", arrType, "items", schemaObj(objType, geminiStyle, Map.of(
                "taskId", Map.of("type", strType),
                "sprintNumber", Map.of("type", intType),
                "assignedEmployeeId", Map.of("type", strType),
                "assignedEmployeeName", Map.of("type", strType),
                "skillMatchScore", Map.of("type", intType),
                "estimatedAllocatedHours", Map.of("type", numType),
                "allocationReason", Map.of("type", strType),
                "flaggedException", Map.of("type", boolType),
                "exceptionReason", Map.of("type", strType)
        ))));

        props.put("unassignedTasks", Map.of("type", arrType, "items", schemaObj(objType, geminiStyle, Map.of(
                "taskId", Map.of("type", strType),
                "taskTitle", Map.of("type", strType),
                "reason", Map.of("type", strType)
        ))));

        props.put("capacitySummary", schemaObj(objType, geminiStyle, Map.of(
                "totalTeamCapacityPerSprint", Map.of("type", numType),
                "effectiveCapacityPerSprint", Map.of("type", numType),
                "totalProjectEffectiveCapacity", Map.of("type", numType),
                "totalAllocatedHours", Map.of("type", numType),
                "bufferPercentage", Map.of("type", numType),
                "utilizationByEmployee", Map.of("type", arrType, "items", schemaObj(objType, geminiStyle, Map.of(
                        "employeeId", Map.of("type", strType),
                        "employeeName", Map.of("type", strType),
                        "existingWorkloadHours", Map.of("type", numType),
                        "maxCapacityPerSprint", Map.of("type", numType),
                        "totalAllocatedHours", Map.of("type", numType),
                        "utilizationPercentage", Map.of("type", intType)
                )))
        )));

        props.put("riskFlags", Map.of("type", arrType, "items", schemaObj(objType, geminiStyle, Map.of(
                "type", Map.of("type", strType, "enum", List.of("OVER_ALLOCATION", "MISSING_SKILL", "DEPENDENCY_CONFLICT", "UNREALISTIC_ESTIMATE", "CAPACITY_VIOLATION", "UNASSIGNED_TASK", "MISSING_REQUIREMENT")),
                "severity", Map.of("type", strType, "enum", List.of("HIGH", "MEDIUM", "LOW")),
                "title", Map.of("type", strType),
                "description", Map.of("type", strType),
                "mitigation", Map.of("type", strType),
                "referenceId", Map.of("type", strType)
        ))));

        props.put("overallSummary", Map.of("type", strType));

        return schemaObj(objType, geminiStyle, props);
    }

    private Map<String, Object> schemaObj(String objType, boolean geminiStyle, Map<String, Object> properties) {
        Map<String, Object> obj = new LinkedHashMap<>();
        obj.put("type", objType);
        if (!geminiStyle) obj.put("additionalProperties", false);
        obj.put("properties", properties);
        obj.put("required", new ArrayList<>(properties.keySet()));
        return obj;
    }
}
