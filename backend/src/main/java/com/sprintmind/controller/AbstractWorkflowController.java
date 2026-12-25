package com.sprintmind.controller;

import com.sprintmind.dto.AbstractReviewDto.*;
import com.sprintmind.service.AbstractAnalysisService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class AbstractWorkflowController {

    private final AbstractAnalysisService abstractAnalysisService;

    public AbstractWorkflowController(AbstractAnalysisService abstractAnalysisService) {
        this.abstractAnalysisService = abstractAnalysisService;
    }

    @PostMapping(value = "/abstract/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AbstractRecordDto upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "projectName", required = false) String projectName
    ) {
        return abstractAnalysisService.uploadAbstract(projectName, file);
    }

    @PostMapping("/abstract/analyze")
    public AbstractRecordDto analyze(@RequestBody AnalyzeRequest request) {
        return abstractAnalysisService.analyzeAbstract(request);
    }

    @GetMapping("/abstracts")
    public List<AbstractRecordDto> list() {
        return abstractAnalysisService.listAll();
    }

    @GetMapping("/abstracts/{id}")
    public AbstractRecordDto get(@PathVariable String id) {
        return abstractAnalysisService.findById(id);
    }

    @PutMapping("/abstracts/{abstractId}/tasks/{taskId}")
    public AbstractRecordDto updateTask(
            @PathVariable String abstractId,
            @PathVariable String taskId,
            @RequestBody TaskReviewUpdateRequest request
    ) {
        return abstractAnalysisService.updateTaskReview(abstractId, taskId, request);
    }

    @PostMapping("/abstracts/{abstractId}/approve-all")
    public AbstractRecordDto approveAll(@PathVariable String abstractId) {
        return abstractAnalysisService.approveAllPending(abstractId);
    }

    @PostMapping("/abstracts/{abstractId}/tasks/{taskId}/regenerate")
    public AbstractRecordDto regenerateTask(
            @PathVariable String abstractId,
            @PathVariable String taskId,
            @RequestParam(value = "preferredProvider", required = false) String preferredProvider
    ) {
        return abstractAnalysisService.regenerateSingleTask(abstractId, taskId, preferredProvider);
    }
}
