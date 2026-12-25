package com.sprintmind.dto;

import jakarta.validation.constraints.NotBlank;

public record ReassignRequest(
        @NotBlank String employeeId,
        String reason
) {}
