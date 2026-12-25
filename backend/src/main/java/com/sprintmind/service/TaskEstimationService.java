package com.sprintmind.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.config.AiProperties;
import com.sprintmind.dto.TaskEstimationDto;
import com.sprintmind.entity.BacklogItem;
import com.sprintmind.repository.BacklogItemRepository;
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
 * AI-Based Task Complexity Estimation Service.
 * Estimates complexity (LOW/MEDIUM/HIGH), Fibonacci story points (1,2,3,5,8,13),
 * development hours, required skills, and implementation risks.
 * Never silently overwrites manually overridden/approved estimates.
 */
@Service
public class TaskEstimationService {

    private static final Logger log = LoggerFactory.getLogger(TaskEstimationService.class);
    private static final int[] FIBONACCI = {1, 2, 3, 5, 8, 13};

    private final AiProperties aiProperties;
    private final BacklogItemRepository backlogItemRepository;
    private final BacklogService backlogService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public TaskEstimationService(
            AiProperties aiProperties,
            BacklogItemRepository backlogItemRepository,
            BacklogService backlogService,
            ObjectMapper objectMapper
    ) {
        this.aiProperties = aiProperties;
        this.backlogItemRepository = backlogItemRepository;
        this.backlogService = backlogService;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    @Transactional
    public TaskEstimationDto.EstimateResult estimateTask(TaskEstimationDto.Request request) {
        BacklogItem existing = null;
        if (request.backlogItemId() != null && !request.backlogItemId().isBlank()) {
            existing = backlogItemRepository.findById(request.backlogItemId().trim()).orElse(null);
        }

        String title = nonBlank(request.title(), existing != null ? existing.getTitle() : "");
        if (title.isBlank()) {
            throw new IllegalArgumentException("Task title (or valid backlogItemId) is required for estimation.");
        }
        String description = nonBlank(request.description(), existing != null ? existing.getDescription() : "");
        List<String> skills = (request.requiredSkills() != null && !request.requiredSkills().isEmpty())
                ? request.requiredSkills()
                : (existing != null ? backlogService.readStringList(existing.getRequiredSkillsJson()) : List.of());
        List<String> deps = (request.dependencies() != null && !request.dependencies().isEmpty())
                ? request.dependencies()
                : (existing != null ? backlogService.readStringList(existing.getDependenciesJson()) : List.of());

        boolean persist = Boolean.TRUE.equals(request.persistToBacklog()) || (existing != null && request.persistToBacklog() == null);
        boolean force = Boolean.TRUE.equals(request.forceOverrideManual());

        // Respect manually approved/overridden estimates unless explicitly forced
        if (existing != null && existing.isEstimateManuallyOverridden() && !force && persist) {
            return new TaskEstimationDto.EstimateResult(
                    existing.getComplexity(),
                    existing.getStoryPoints(),
                    existing.getEstimatedHours(),
                    skills,
                    backlogService.readStringList(existing.getAiRisksJson()),
                    "Kept manually approved estimate. Pass forceOverrideManual=true to re-run AI estimation.",
                    "manual-locked",
                    true
            );
        }

        TaskEstimationDto.EstimateResult computed = computeEstimate(
                title, description, skills, deps, request.expectedFunctionality(), request.preferredProvider());

        if (existing != null && persist) {
            existing.setAiEstimatedComplexity(computed.complexity());
            existing.setAiEstimatedStoryPoints(computed.storyPoints());
            existing.setAiEstimatedHours(computed.estimatedHours());
            existing.setAiEstimationReason(computed.reason());
            existing.setAiRisksJson(backlogService.writeJson(computed.risks()));
            if (!existing.isEstimateManuallyOverridden() || force) {
                existing.setComplexity(computed.complexity());
                existing.setStoryPoints(computed.storyPoints());
                existing.setEstimatedHours(computed.estimatedHours());
                if (!computed.requiredSkills().isEmpty()) {
                    existing.setRequiredSkillsJson(backlogService.writeJson(computed.requiredSkills()));
                }
                if (force) {
                    existing.setEstimateManuallyOverridden(false);
                }
            }
            backlogItemRepository.save(existing);
        }

        return computed;
    }

    public TaskEstimationDto.EstimateResult computeEstimate(
            String title,
            String description,
            List<String> requiredSkills,
            List<String> dependencies,
            String expectedFunctionality,
            String preferredProvider
    ) {
        String provider = resolveProvider(preferredProvider);
        String prompt = buildPrompt(title, description, requiredSkills, dependencies, expectedFunctionality);

        if ("gemini".equals(provider)) {
            try {
                String raw = stripFences(callGemini(prompt));
                return normalizeResult(objectMapper.readValue(raw, TaskEstimationDto.EstimateResult.class), requiredSkills, "gemini");
            } catch (Exception ex) {
                log.warn("Gemini task estimation failed, using deterministic estimator: {}", ex.getMessage());
            }
        } else if ("openai".equals(provider)) {
            try {
                String raw = stripFences(callOpenAi(prompt));
                return normalizeResult(objectMapper.readValue(raw, TaskEstimationDto.EstimateResult.class), requiredSkills, "openai");
            } catch (Exception ex) {
                log.warn("OpenAI task estimation failed, using deterministic estimator: {}", ex.getMessage());
            }
        }

        return heuristicEstimate(title, description, requiredSkills, dependencies, expectedFunctionality);
    }

    /**
     * Transparent deterministic baseline estimator used when no LLM API key is configured.
     */
    public TaskEstimationDto.EstimateResult heuristicEstimate(
            String title,
            String description,
            List<String> providedSkills,
            List<String> dependencies,
            String expectedFunctionality
    ) {
        String combined = (title + " " + nonBlank(description, "") + " " + nonBlank(expectedFunctionality, "")).toLowerCase(Locale.ROOT);
        int score = 2; // baseline
        List<String> factors = new ArrayList<>();
        List<String> risks = new ArrayList<>();
        LinkedHashSet<String> inferredSkills = new LinkedHashSet<>(providedSkills != null ? providedSkills : List.of());

        if (containsAny(combined, "oauth", "sso", "jwt", "security", "rbac", "encrypt", "auth")) {
            score += 3;
            factors.add("security/authentication logic");
            risks.add("Authentication edge cases and token lifecycle security");
            if (inferredSkills.isEmpty()) inferredSkills.addAll(List.of("Java", "Spring Boot", "REST API"));
        }
        if (containsAny(combined, "payment", "stripe", "webhook", "idempoten", "billing", "transaction", "lock")) {
            score += 3;
            factors.add("payment/transactional reliability");
            risks.add("External gateway webhook retries and idempotency guarantees");
        }
        if (containsAny(combined, "kubernetes", "k8s", "terraform", "ci/cd", "zero-downtime", "blue-green", "autoscal", "aws", "cloud")) {
            score += 3;
            factors.add("cloud infrastructure/DevOps automation");
            risks.add("Environment parity and deployment rollback safety");
            if (inferredSkills.isEmpty()) inferredSkills.addAll(List.of("Docker", "Kubernetes", "CI/CD"));
        }
        if (containsAny(combined, "migration", "postgresql", "database", "schema", "query", "index", "concurrent", "load test")) {
            score += 2;
            factors.add("database/performance engineering");
            risks.add("Database integration complexity and migration rollback risk");
        }
        if (containsAny(combined, "ai", "llm", "gemini", "openai", "schema validation", "ml", "predict")) {
            score += 3;
            factors.add("AI/LLM structured output integration");
            risks.add("LLM latency, output schema validation, and fallback handling");
        }
        if (containsAny(combined, "dashboard", "chart", "analytics", "real-time", "drag-and-drop", "csv", "pdf", "docx")) {
            score += 2;
            factors.add("rich interactive UI or file parsing");
        }
        if (containsAny(combined, "playwright", "cypress", "e2e", "regression", "integration test")) {
            score += 2;
            factors.add("end-to-end automated testing");
            if (inferredSkills.isEmpty()) inferredSkills.addAll(List.of("Playwright", "API Testing"));
        }
        if (containsAny(combined, "illustration", "empty-state", "copy", "typo", "label", "tooltip", "docs", "readme", "sunset header")) {
            score -= 2;
            factors.add("localized UI polish or documentation scope");
        }

        // Skill breadth and dependencies add coordination effort
        int skillCount = inferredSkills.size();
        if (skillCount >= 4) score += 2;
        else if (skillCount >= 3) score += 1;

        int depCount = dependencies != null ? dependencies.size() : 0;
        if (depCount >= 2) {
            score += 2;
            risks.add("Blocked/coordinated by " + depCount + " upstream dependencies: " + String.join(", ", dependencies));
        } else if (depCount == 1) {
            score += 1;
            risks.add("Depends on completion of " + dependencies.get(0));
        }

        int descWords = combined.trim().split("\\s+").length;
        if (descWords > 35) score += 1;

        if (inferredSkills.isEmpty()) {
            if (containsAny(combined, "react", "ui", "frontend", "tailwind", "accessibility", "modal")) {
                inferredSkills.addAll(List.of("React", "Tailwind CSS"));
            } else if (containsAny(combined, "api", "endpoint", "backend", "service")) {
                inferredSkills.addAll(List.of("Java", "Spring Boot", "REST API"));
            } else {
                inferredSkills.add("Full-Stack Dev");
            }
        }

        score = Math.max(1, Math.min(12, score));
        String complexity;
        int rawPoints;
        double estHours;

        if (score >= 8) {
            complexity = "HIGH";
            rawPoints = score >= 11 ? 13 : 8;
            estHours = score >= 11 ? 20.0 : 14.0;
        } else if (score >= 4) {
            complexity = "MEDIUM";
            rawPoints = score >= 6 ? 5 : 3;
            estHours = score >= 6 ? 10.0 : 8.0;
        } else {
            complexity = "LOW";
            rawPoints = score <= 2 ? 1 : 2;
            estHours = score <= 2 ? 4.0 : 6.0;
        }

        int storyPoints = snapToFibonacci(rawPoints);
        if (risks.isEmpty()) {
            risks.add("Standard scope; verify acceptance criteria before starting.");
        }

        String reason = factors.isEmpty()
                ? String.format("Estimated as %s (%d pts / %.0fh) based on scope size, %d required skill(s), and %d dependency link(s).",
                        complexity, storyPoints, estHours, inferredSkills.size(), depCount)
                : String.format("Estimated as %s (%d pts / %.0fh) due to %s (%d skill(s), %d dependency link(s)).",
                        complexity, storyPoints, estHours, String.join(", ", factors), inferredSkills.size(), depCount);

        return new TaskEstimationDto.EstimateResult(
                complexity,
                storyPoints,
                estHours,
                new ArrayList<>(inferredSkills),
                risks,
                reason,
                "heuristic-estimator-v1",
                false
        );
    }

    public int snapToFibonacci(int value) {
        int best = FIBONACCI[0];
        int minDiff = Math.abs(value - best);
        for (int f : FIBONACCI) {
            int diff = Math.abs(value - f);
            if (diff < minDiff) {
                minDiff = diff;
                best = f;
            }
        }
        return best;
    }

    private TaskEstimationDto.EstimateResult normalizeResult(
            TaskEstimationDto.EstimateResult raw,
            List<String> fallbackSkills,
            String provider
    ) {
        String comp = raw.complexity() == null ? "MEDIUM" : raw.complexity().trim().toUpperCase(Locale.ROOT);
        if (!comp.equals("LOW") && !comp.equals("HIGH")) comp = "MEDIUM";
        int pts = snapToFibonacci(Math.max(1, raw.storyPoints()));
        double hrs = Math.max(1.0, Math.round(raw.estimatedHours() * 2.0) / 2.0);
        List<String> skills = (raw.requiredSkills() != null && !raw.requiredSkills().isEmpty())
                ? raw.requiredSkills()
                : (fallbackSkills != null ? fallbackSkills : List.of());
        List<String> risks = raw.risks() != null ? raw.risks() : List.of();
        String reason = nonBlank(raw.reason(), "Estimated via " + provider + " based on task scope and technical requirements.");
        return new TaskEstimationDto.EstimateResult(comp, pts, hrs, skills, risks, reason, provider, false);
    }

    private String resolveProvider(String preferred) {
        String req = (preferred != null && !preferred.isBlank()) ? preferred.toLowerCase(Locale.ROOT) : aiProperties.getProvider().toLowerCase(Locale.ROOT);
        boolean hasGemini = aiProperties.getGemini().getApiKey() != null && !aiProperties.getGemini().getApiKey().isBlank();
        boolean hasOpenai = aiProperties.getOpenai().getApiKey() != null && !aiProperties.getOpenai().getApiKey().isBlank();
        if ("heuristic".equals(req)) return "heuristic";
        if ("gemini".equals(req) && hasGemini) return "gemini";
        if ("openai".equals(req) && hasOpenai) return "openai";
        if (hasGemini) return "gemini";
        if (hasOpenai) return "openai";
        return "heuristic";
    }

    private String buildPrompt(String title, String description, List<String> skills, List<String> deps, String expected) {
        return """
                You are a Senior Software Engineer estimating task complexity for Agile sprint planning.
                Analyze this task and return ONLY valid JSON (no markdown fences):
                {
                  "complexity": "LOW" | "MEDIUM" | "HIGH",
                  "storyPoints": 1 | 2 | 3 | 5 | 8 | 13,
                  "estimatedHours": number,
                  "requiredSkills": ["string"],
                  "risks": ["string"],
                  "reason": "concise explanation"
                }

                Task Title: {{TITLE}}
                Description: {{DESC}}
                Expected Functionality: {{EXPECTED}}
                Known Required Skills: {{SKILLS}}
                Dependencies: {{DEPS}}
                """
                .replace("{{TITLE}}", title)
                .replace("{{DESC}}", nonBlank(description, "(none)"))
                .replace("{{EXPECTED}}", nonBlank(expected, "(same as description)"))
                .replace("{{SKILLS}}", skills.isEmpty() ? "(infer)" : String.join(", ", skills))
                .replace("{{DEPS}}", deps.isEmpty() ? "(none)" : String.join(", ", deps));
    }

    private String callGemini(String prompt) throws Exception {
        String endpoint = aiProperties.getGemini().getBaseUrl()
                + "/models/" + aiProperties.getGemini().getModel()
                + ":generateContent?key=" + aiProperties.getGemini().getApiKey();
        Map<String, Object> schema = Map.of(
                "type", "OBJECT",
                "properties", Map.of(
                        "complexity", Map.of("type", "STRING", "enum", List.of("LOW", "MEDIUM", "HIGH")),
                        "storyPoints", Map.of("type", "INTEGER"),
                        "estimatedHours", Map.of("type", "NUMBER"),
                        "requiredSkills", Map.of("type", "ARRAY", "items", Map.of("type", "STRING")),
                        "risks", Map.of("type", "ARRAY", "items", Map.of("type", "STRING")),
                        "reason", Map.of("type", "STRING")
                ),
                "required", List.of("complexity", "storyPoints", "estimatedHours", "requiredSkills", "risks", "reason")
        );
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of("temperature", 0.1, "responseMimeType", "application/json", "responseSchema", schema)
        );
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(endpoint)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body))).build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) throw new IllegalStateException("Gemini HTTP " + resp.statusCode());
        JsonNode root = objectMapper.readTree(resp.body());
        return root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText();
    }

    private String callOpenAi(String prompt) throws Exception {
        String endpoint = aiProperties.getOpenai().getBaseUrl() + "/chat/completions";
        Map<String, Object> schema = Map.of(
                "type", "object",
                "additionalProperties", false,
                "properties", Map.of(
                        "complexity", Map.of("type", "string", "enum", List.of("LOW", "MEDIUM", "HIGH")),
                        "storyPoints", Map.of("type", "integer"),
                        "estimatedHours", Map.of("type", "number"),
                        "requiredSkills", Map.of("type", "array", "items", Map.of("type", "string")),
                        "risks", Map.of("type", "array", "items", Map.of("type", "string")),
                        "reason", Map.of("type", "string")
                ),
                "required", List.of("complexity", "storyPoints", "estimatedHours", "requiredSkills", "risks", "reason")
        );
        Map<String, Object> body = Map.of(
                "model", aiProperties.getOpenai().getModel(),
                "temperature", 0.1,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "response_format", Map.of("type", "json_schema", "json_schema", Map.of("name", "task_estimate", "strict", true, "schema", schema))
        );
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(endpoint)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + aiProperties.getOpenai().getApiKey())
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body))).build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) throw new IllegalStateException("OpenAI HTTP " + resp.statusCode());
        JsonNode root = objectMapper.readTree(resp.body());
        return root.path("choices").path(0).path("message").path("content").asText();
    }

    private String stripFences(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            if (nl >= 0) t = t.substring(nl + 1);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    private String nonBlank(String a, String b) {
        return (a != null && !a.isBlank()) ? a.trim() : (b != null ? b.trim() : "");
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }
}
