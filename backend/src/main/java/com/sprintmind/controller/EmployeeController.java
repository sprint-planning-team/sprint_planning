package com.sprintmind.controller;

import com.sprintmind.dto.BulkImportResult;
import com.sprintmind.dto.EmployeeDto;
import com.sprintmind.service.CsvImportExportService;
import com.sprintmind.service.EmployeeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final CsvImportExportService csvService;

    public EmployeeController(EmployeeService employeeService, CsvImportExportService csvService) {
        this.employeeService = employeeService;
        this.csvService = csvService;
    }

    @GetMapping
    public List<EmployeeDto> list() {
        return employeeService.findAll();
    }

    @GetMapping("/{id}")
    public EmployeeDto get(@PathVariable String id) {
        return employeeService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeDto create(@Valid @RequestBody EmployeeDto dto) {
        return employeeService.create(dto);
    }

    @PutMapping("/{id}")
    public EmployeeDto update(@PathVariable String id, @Valid @RequestBody EmployeeDto dto) {
        return employeeService.update(id, dto);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        employeeService.delete(id);
    }

    @PostMapping(value = "/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    public BulkImportResult importJson(@RequestBody List<@Valid EmployeeDto> employees) {
        int imported = 0;
        for (EmployeeDto dto : employees) {
            employeeService.upsert(dto);
            imported++;
        }
        return new BulkImportResult(imported, 0, List.of());
    }

    @PostMapping(value = "/import-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BulkImportResult importCsv(@RequestParam("file") MultipartFile file) throws Exception {
        String content = new String(file.getBytes(), StandardCharsets.UTF_8);
        return csvService.importEmployeesCsv(content, employeeService);
    }
}
