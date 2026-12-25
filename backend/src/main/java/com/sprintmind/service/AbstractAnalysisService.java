package com.sprintmind.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.dto.*;
import com.sprintmind.dto.AbstractReviewDto.*;
import com.sprintmind.entity.ProjectAbstractRecord;
import com.sprintmind.exception.ResourceNotFoundException;
import com.sprintmind.repository.ProjectAbstractRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

/**
 * Manages the Project Abstract Upload -> Analyze -> Review/Approve Backlog workflow.
 * Does NOT allocate employees until the user explicitly approves tasks and triggers sprint generation.
 */
@Service
public class AbstractAnalysisService {

    private final ProjectAbstractRepository repository;
    private final DocumentTextExtractorService extractorService;
    private final AbstractToSprintService abstractToSprintService;
    private final TaskEstimationService estimationService;
    private final ObjectMapper objectMapper;

    public AbstractAnalysisService(
            ProjectAbstractRepository repository,
            DocumentTextExtractorService extractorService,
            AbstractToSprintService abstractToSprintService,
            TaskEstimationService estimationService,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.extractorService = extractorService;
        this.abstractToSprintService = abstractToSprintService;
        this.estimationService = estimationService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AbstractRecordDto uploadAbstract(String projectName, MultipartFile file) {
        DocumentTextExtractorService.ExtractedDocument doc = extractorService.extract(file);
        String resolvedName = (projectName != null && !projectName.isBlank())
                ? projectName.trim()
                : doc.originalFilename().replaceFirst("\\.[^.]+$", "");

        ProjectAbstractRecord record = new ProjectAbstractRecord();
        record.setId("ABS-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        record.setProjectName(resolvedName);
        record.setOriginalFilename(doc.originalFilename());
        record.setFileType(doc.fileType());
        record.setExtractedText(doc.text());
        record.setCharacterCount(doc.text().length());
        record.setStatus("UPLOADED");
        return toDto(repository.save(record));
    }

    @Transactional
    public AbstractRecordDto analyzeAbstract(AnalyzeRequest request) {
        ProjectAbstractRecord record;
        if (request.abstractId() != null && !request.abstractId().isBlank()) {
            record = getEntity(request.abstractId().trim());
            if (request.projectName() != null && !request.projectName().isBlank()) {
                record.setProjectName(request.projectName().trim());
            }
            if (request.abstractText() != null && !request.abstractText().isBlank()) {
                record.setExtractedText(request.abstractText().trim());
                record.setCharacterCount(record.getExtractedText().length());
            }
        } else {
            if (request.abstractText() == null || request.abstractText().isBlank()) {
                throw new IllegalArgumentException("Either abstractId or abstractText is required.");
            }
            record = new ProjectAbstractRecord();
            record.setId("ABS-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
            record.setProjectName(request.projectName() != null && !request.projectName().isBlank()
                    ? request.projectName().trim() : "Untitled Project");
            record.setFileType("PASTED");
            record.setExtractedText(request.abstractText().trim());
            record.setCharacterCount(record.getExtractedText().length());
        }

        // Reuse existing AbstractToSprintService strictly for requirements & backlog extraction (no team commitment yet)
        ProjectPlanResponse analysis = abstractToSprintService.generateProjectPlan(new ProjectPlanRequest(
                record.getProjectName(),
                record.getExtractedText(),
                request.totalProjectDurationWeeks() != null ? request.totalProjectDurationWeeks() : 6,
                request.sprintDurationWeeks() != null ? request.sprintDurationWeeks() : 2,
                request.bufferPercentage() != null ? request.bufferPercentage() : 15.0,
                List.of(),
                Map.of(),
                request.preferredProvider(),
                false
        ));

        List<ReviewableTask> reviewable = new ArrayList<>();
        for (ProjectPlanResponse.GeneratedTask gt : analysis.generatedBacklog()) {
            TaskEstimationDto.EstimateResult est = estimationService.heuristicEstimate(
                    gt.title(), gt.description(), gt.requiredSkills(), gt.dependencies(), "");
            boolean inferred = gt.taskType().equalsIgnoreCase("DEVOPS")
                    || gt.taskType().equalsIgnoreCase("TESTING")
                    || gt.module().toLowerCase(Locale.ROOT).contains("core architecture");
            reviewable.add(new ReviewableTask(
                    gt.id(),
                    gt.module(),
                    gt.title(),
                    gt.description(),
                    gt.taskType(),
                    gt.priority(),
                    est.complexity(),
                    gt.requiredSkills(),
                    gt.estimatedHours(),
                    estimationService.snapToFibonacci(gt.storyPoints()),
                    gt.dependencies(),
                    gt.acceptanceCriteria(),
                    inferred,
                    "PENDING",
                    est.risks()
            ));
        }

        Map<String, Object> analysisPayload = new LinkedHashMap<>();
        analysisPayload.put("projectOverview", analysis.projectOverview());
        analysisPayload.put("requirementsAnalysis", analysis.requirementsAnalysis());
        analysisPayload.put("assumptions", analysis.assumptions());

        record.setAnalysisJson(writeJson(analysisPayload));
        record.setGeneratedTasksJson(writeJson(reviewable));
        record.setApprovedTaskIdsJson("[]");
        record.setStatus("ANALYZED");
        record.setProviderUsed(analysis.metadata() != null ? analysis.metadata().providerUsed() : "heuristic");
        record.setModelUsed(analysis.metadata() != null ? analysis.metadata().modelUsed() : "abstract-to-sprint-engine-v1");

        return toDto(repository.save(record));
    }

    public List<AbstractRecordDto> listAll() {
        return repository.findAllByOrderByCreatedAtDesc().stream().map(this::toDto).toList();
    }

    public AbstractRecordDto findById(String id) {
        return toDto(getEntity(id));
    }

    public ProjectAbstractRecord getEntity(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project abstract not found: " + id));
    }

    @Transactional
    public AbstractRecordDto updateTaskReview(String abstractId, String taskId, TaskReviewUpdateRequest req) {
        ProjectAbstractRecord record = getEntity(abstractId);
        List<ReviewableTask> tasks = readTasks(record.getGeneratedTasksJson());
        boolean found = false;
        List<ReviewableTask> updated = new ArrayList<>();
        Set<String> approvedIds = new LinkedHashSet<>(readStringList(record.getApprovedTaskIdsJson()));

        for (ReviewableTask t : tasks) {
            if (!t.id().equals(taskId)) {
                updated.add(t);
                continue;
            }
            found = true;
            String reviewStatus = req.reviewStatus() != null && !req.reviewStatus().isBlank()
                    ? req.reviewStatus().trim().toUpperCase(Locale.ROOT)
                    : t.reviewStatus();
            if (!reviewStatus.equals("APPROVED") && !reviewStatus.equals("REJECTED")) {
                reviewStatus = "PENDING";
            }
            if ("APPROVED".equals(reviewStatus)) approvedIds.add(taskId);
            else approvedIds.remove(taskId);

            updated.add(new ReviewableTask(
                    t.id(),
                    req.module() != null && !req.module().isBlank() ? req.module().trim() : t.module(),
                    req.title() != null && !req.title().isBlank() ? req.title().trim() : t.title(),
                    req.description() != null ? req.description().trim() : t.description(),
                    t.taskType(),
                    req.priority() != null && !req.priority().isBlank() ? req.priority().trim() : t.priority(),
                    req.complexity() != null && !req.complexity().isBlank() ? req.complexity().trim().toUpperCase(Locale.ROOT) : t.complexity(),
                    req.requiredSkills() != null ? req.requiredSkills() : t.requiredSkills(),
                    req.estimatedHours() != null && req.estimatedHours() >= 0.5 ? req.estimatedHours() : t.estimatedHours(),
                    req.storyPoints() != null && req.storyPoints() >= 1 ? estimationService.snapToFibonacci(req.storyPoints()) : t.storyPoints(),
                    req.dependencies() != null ? req.dependencies() : t.dependencies(),
                    t.acceptanceCriteria(),
                    t.inferredRequirement(),
                    reviewStatus,
                    t.risks()
            ));
        }

        if (!found) {
            throw new ResourceNotFoundException("Generated task not found: " + taskId);
        }

        record.setGeneratedTasksJson(writeJson(updated));
        record.setApprovedTaskIdsJson(writeJson(new ArrayList<>(approvedIds)));
        if (!approvedIds.isEmpty() && "ANALYZED".equals(record.getStatus())) {
            record.setStatus("APPROVED");
        }
        return toDto(repository.save(record));
    }

    @Transactional
    public AbstractRecordDto approveAllPending(String abstractId) {
        ProjectAbstractRecord record = getEntity(abstractId);
        List<ReviewableTask> tasks = readTasks(record.getGeneratedTasksJson());
        Set<String> approvedIds = new LinkedHashSet<>();
        List<ReviewableTask> updated = tasks.stream().map(t -> {
            if ("REJECTED".equals(t.reviewStatus())) return t;
            approvedIds.add(t.id());
            return new ReviewableTask(
                    t.id(), t.module(), t.title(), t.description(), t.taskType(),
                    t.priority(), t.complexity(), t.requiredSkills(), t.estimatedHours(),
                    t.storyPoints(), t.dependencies(), t.acceptanceCriteria(),
                    t.inferredRequirement(), "APPROVED", t.risks()
            );
        }).toList();

        record.setGeneratedTasksJson(writeJson(updated));
        record.setApprovedTaskIdsJson(writeJson(new ArrayList<>(approvedIds)));
        if (!approvedIds.isEmpty()) record.setStatus("APPROVED");
        return toDto(repository.save(record));
    }

    @Transactional
    public AbstractRecordDto regenerateSingleTask(String abstractId, String taskId, String preferredProvider) {
        ProjectAbstractRecord record = getEntity(abstractId);
        List<ReviewableTask> tasks = readTasks(record.getGeneratedTasksJson());
        boolean found = false;
        List<ReviewableTask> updated = new ArrayList<>();

        for (ReviewableTask t : tasks) {
            if (!t.id().equals(taskId)) {
                updated.add(t);
                continue;
            }
            found = true;
            TaskEstimationDto.EstimateResult est = estimationService.computeEstimate(
                    t.title(), t.description(), t.requiredSkills(), t.dependencies(),
                    "Re-evaluated task for project: " + record.getProjectName(), preferredProvider);
            updated.add(new ReviewableTask(
                    t.id(), t.module(), t.title(), t.description(), t.taskType(),
                    t.priority(), est.complexity(), est.requiredSkills(),
                    est.estimatedHours(), est.storyPoints(), t.dependencies(),
                    t.acceptanceCriteria(), t.inferredRequirement(), "PENDING", est.risks()
            ));
        }

        if (!found) throw new ResourceNotFoundException("Generated task not found: " + taskId);
        record.setGeneratedTasksJson(writeJson(updated));
        return toDto(repository.save(record));
    }

    public AbstractRecordDto toDto(ProjectAbstractRecord record) {
        Map<String, Object> analysis = readAnalysis(record.getAnalysisJson());
        ProjectPlanResponse.ProjectOverview overview = convert(analysis.get("projectOverview"), ProjectPlanResponse.ProjectOverview.class);
        ProjectPlanResponse.RequirementsAnalysis reqs = convert(analysis.get("requirementsAnalysis"), ProjectPlanResponse.RequirementsAnalysis.class);
        List<String> assumptions = analysis.get("assumptions") != null
                ? objectMapper.convertValue(analysis.get("assumptions"), new TypeReference<List<String>>() {})
                : List.of();
        return new AbstractRecordDto(
                record.getId(),
                record.getProjectName(),
                record.getOriginalFilename(),
                record.getFileType(),
                record.getExtractedText(),
                record.getCharacterCount(),
                record.getStatus(),
                overview,
                reqs,
                assumptions,
                readTasks(record.getGeneratedTasksJson()),
                readStringList(record.getApprovedTaskIdsJson()),
                record.getProviderUsed(),
                record.getModelUsed(),
                record.getCreatedAt(),
                record.getUpdatedAt()
        );
    }

    public List<ReviewableTask> readTasks(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<ReviewableTask>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<String> readStringList(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private Map<String, Object> readAnalysis(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private <T> T convert(Object raw, Class<T> clazz) {
        if (raw == null) return null;
        try {
            return objectMapper.convertValue(raw, clazz);
        } catch (Exception e) {
            return null;
        }
    }

    public String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
