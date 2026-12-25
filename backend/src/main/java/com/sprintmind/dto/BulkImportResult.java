package com.sprintmind.dto;

import java.util.List;

public record BulkImportResult(
        int importedCount,
        int skippedCount,
        List<String> errors
) {}
