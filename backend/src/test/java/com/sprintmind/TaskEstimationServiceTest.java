package com.sprintmind;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.config.AiProperties;
import com.sprintmind.dto.TaskEstimationDto;
import com.sprintmind.entity.BacklogItem;
import com.sprintmind.repository.BacklogItemRepository;
import com.sprintmind.service.BacklogService;
import com.sprintmind.service.TaskEstimationService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TaskEstimationServiceTest {

    private static final Set<Integer> FIBONACCI = Set.of(1, 2, 3, 5, 8, 13);

    @Test
    void estimatesHighComplexityAndValidFibonacciPoints() {
        BacklogItemRepository repo = Mockito.mock(BacklogItemRepository.class);
        ObjectMapper mapper = new ObjectMapper();
        BacklogService backlogService = new BacklogService(repo, mapper);
        AiProperties ai = new AiProperties();
        ai.setProvider("heuristic");
        TaskEstimationService service = new TaskEstimationService(ai, repo, backlogService, mapper);

        TaskEstimationDto.EstimateResult res = service.heuristicEstimate(
                "OAuth2 SSO & Payment Webhook Migration",
                "Implement JWT RBAC security with Stripe webhook idempotency and PostgreSQL migration lock.",
                List.of("Java", "Spring Boot", "PostgreSQL", "REST API"),
                List.of("TASK-01", "TASK-02"),
                "Zero duplicate payment charges under concurrent retries"
        );

        assertEquals("HIGH", res.complexity());
        assertTrue(FIBONACCI.contains(res.storyPoints()));
        assertTrue(res.estimatedHours() >= 12);
        assertFalse(res.risks().isEmpty());
        assertNotNull(res.reason());
    }

    @Test
    void respectsManuallyApprovedEstimateLock() {
        BacklogItemRepository repo = Mockito.mock(BacklogItemRepository.class);
        BacklogItem existing = new BacklogItem();
        existing.setId("TASK-LOCK");
        existing.setTitle("Custom Task");
        existing.setComplexity("LOW");
        existing.setStoryPoints(2);
        existing.setEstimatedHours(4.0);
        existing.setEstimateManuallyOverridden(true);
        existing.setRequiredSkillsJson("[\"React\"]");
        existing.setDependenciesJson("[]");
        existing.setAiRisksJson("[]");
        Mockito.when(repo.findById("TASK-LOCK")).thenReturn(Optional.of(existing));

        ObjectMapper mapper = new ObjectMapper();
        TaskEstimationService service = new TaskEstimationService(new AiProperties(), repo, new BacklogService(repo, mapper), mapper);

        var res = service.estimateTask(new TaskEstimationDto.Request(
                "TASK-LOCK", null, "Huge OAuth Kubernetes migration", null, null, null, false, true, "heuristic"));

        assertTrue(res.skippedDueToManualOverride());
        assertEquals("LOW", res.complexity());
        assertEquals(2, res.storyPoints());
        assertEquals(4.0, res.estimatedHours());
    }
}
