package com.sprintmind.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record SprintDelayPredictionDto(
        String id,
        String sprintId,
        String sprintName,
        int delayProbability,
        String riskLevel,          // LOW | MEDIUM | HIGH
        String predictedStatus,    // ON_TRACK | WATCH | AT_RISK | DELAYED
        LocalDate expectedCompletionDate,
        String modelType,          // RULE_BASED_BASELINE (explicitly NOT a trained ML model)
        String modelDisclaimer,
        List<String> riskFactors,
        List<String> recommendations,
        Map<String, Object> metricsSnapshot,
        String explanation,
        Instant createdAt
) {}
