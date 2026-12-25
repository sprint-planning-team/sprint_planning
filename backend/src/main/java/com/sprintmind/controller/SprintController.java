package com.sprintmind.controller;

import com.sprintmind.dto.AbstractReviewDto.GenerateSprintFromAbstractRequest;
import com.sprintmind.dto.ReassignRequest;
import com.sprintmind.dto.SprintDelayPredictionDto;
import com.sprintmind.dto.SprintGenerateRequest;
import com.sprintmind.dto.SprintResponseDto;
import com.sprintmind.service.CsvImportExportService;
import com.sprintmind.service.SprintDelayPredictionService;
import com.sprintmind.service.SprintGenerationService;
import com.sprintmind.service.SprintService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sprints")
public class SprintController {

    private final SprintService sprintService;
    private final SprintGenerationService sprintGenerationService;
    private final SprintDelayPredictionService predictionService;
    private final CsvImportExportService csvService;

    public SprintController(
            SprintService sprintService,
            SprintGenerationService sprintGenerationService,
            SprintDelayPredictionService predictionService,
            CsvImportExportService csvService
    ) {
        this.sprintService = sprintService;
        this.sprintGenerationService = sprintGenerationService;
        this.predictionService = predictionService;
        this.csvService = csvService;
    }

    @GetMapping
    public List<SprintResponseDto> list() {
        return sprintService.findAll();
    }

    @GetMapping("/{id}")
    public SprintResponseDto get(@PathVariable String id) {
        return sprintService.findById(id);
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public SprintResponseDto generate(@Valid @RequestBody SprintGenerateRequest request) {
        return sprintService.generateSprint(request);
    }

    @PostMapping("/generate-from-abstract")
    @ResponseStatus(HttpStatus.CREATED)
    public SprintResponseDto generateFromAbstract(@RequestBody GenerateSprintFromAbstractRequest request) {
        return sprintGenerationService.generateFromAbstract(request);
    }

    @PostMapping("/{id}/predict-delay")
    public SprintDelayPredictionDto predictDelay(@PathVariable String id) {
        return predictionService.predictAndPersist(id);
    }

    @GetMapping("/{id}/predictions")
    public List<SprintDelayPredictionDto> predictionHistory(@PathVariable String id) {
        return predictionService.getHistory(id);
    }

    @PatchMapping("/{sprintId}/status")
    public SprintResponseDto updateSprintStatus(
            @PathVariable String sprintId,
            @RequestBody Map<String, String> body
    ) {
        LocalDate actualEnd = (body.get("actualEndDate") != null && !body.get("actualEndDate").isBlank())
                ? LocalDate.parse(body.get("actualEndDate")) : null;
        return sprintService.updateSprintStatus(sprintId, body.get("status"), actualEnd);
    }

    @PatchMapping("/{sprintId}/allocations/{allocationId}/reassign")
    public SprintResponseDto reassign(
            @PathVariable String sprintId,
            @PathVariable String allocationId,
            @Valid @RequestBody ReassignRequest request
    ) {
        return sprintService.reassignTask(sprintId, allocationId, request);
    }

    @PatchMapping("/{sprintId}/allocations/{allocationId}/status")
    public SprintResponseDto updateStatus(
            @PathVariable String sprintId,
            @PathVariable String allocationId,
            @RequestBody Map<String, String> body
    ) {
        return sprintService.updateAllocationStatus(sprintId, allocationId, body.get("status"));
    }

    @PatchMapping("/{sprintId}/allocations/{allocationId}/tracking")
    public SprintResponseDto updateTracking(
            @PathVariable String sprintId,
            @PathVariable String allocationId,
            @RequestBody Map<String, Object> body
    ) {
        String status = body.get("status") != null ? String.valueOf(body.get("status")) : null;
        Double actualHours = body.get("actualHours") != null && !String.valueOf(body.get("actualHours")).isBlank()
                ? Double.valueOf(String.valueOf(body.get("actualHours"))) : null;
        Boolean blocked = body.get("blocked") != null ? Boolean.valueOf(String.valueOf(body.get("blocked"))) : null;
        Boolean delayed = body.get("delayed") != null ? Boolean.valueOf(String.valueOf(body.get("delayed"))) : null;
        return sprintService.updateAllocationTracking(sprintId, allocationId, status, actualHours, blocked, delayed);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        sprintService.deleteSprint(id);
    }

    @GetMapping(value = "/{id}/export/csv", produces = "text/csv")
    public ResponseEntity<String> exportCsv(@PathVariable String id) {
        SprintResponseDto sprint = sprintService.findById(id);
        String csv = csvService.exportSprintCsv(sprint);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + id + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    @GetMapping(value = "/{id}/export/json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SprintResponseDto> exportJson(@PathVariable String id) {
        SprintResponseDto sprint = sprintService.findById(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + id + ".json\"")
                .body(sprint);
    }
}
