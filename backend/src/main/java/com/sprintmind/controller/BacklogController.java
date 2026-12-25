package com.sprintmind.controller;

import com.sprintmind.dto.BacklogItemDto;
import com.sprintmind.dto.BulkImportResult;
import com.sprintmind.service.BacklogService;
import com.sprintmind.service.CsvImportExportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/backlog")
public class BacklogController {

    private final BacklogService backlogService;
    private final CsvImportExportService csvService;

    public BacklogController(BacklogService backlogService, CsvImportExportService csvService) {
        this.backlogService = backlogService;
        this.csvService = csvService;
    }

    @GetMapping
    public List<BacklogItemDto> list() {
        return backlogService.findAll();
    }

    @GetMapping("/{id}")
    public BacklogItemDto get(@PathVariable String id) {
        return backlogService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BacklogItemDto create(@Valid @RequestBody BacklogItemDto dto) {
        return backlogService.create(dto);
    }

    @PutMapping("/{id}")
    public BacklogItemDto update(@PathVariable String id, @Valid @RequestBody BacklogItemDto dto) {
        return backlogService.update(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        backlogService.delete(id);
    }

    @PostMapping(value = "/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    public BulkImportResult importJson(@RequestBody List<@Valid BacklogItemDto> items) {
        int imported = 0;
        for (BacklogItemDto dto : items) {
            backlogService.upsert(dto);
            imported++;
        }
        return new BulkImportResult(imported, 0, List.of());
    }

    @PostMapping(value = "/import-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BulkImportResult importCsv(@RequestParam("file") MultipartFile file) throws Exception {
        String content = new String(file.getBytes(), StandardCharsets.UTF_8);
        return csvService.importBacklogCsv(content, backlogService);
    }
}
