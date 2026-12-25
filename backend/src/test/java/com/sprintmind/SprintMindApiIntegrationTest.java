package com.sprintmind;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:sprintmind_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "app.seed-enabled=true",
        "app.ai.provider=heuristic"
})
class SprintMindApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullEndToEndAbstractToAnalyticsWorkflow() throws Exception {
        // 1. Existing endpoints still healthy
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // 2. AI Task Complexity Estimation
        mockMvc.perform(post("/api/tasks/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Build OAuth2 Payment Webhook Service",
                                  "description": "Handle Stripe webhook idempotency with PostgreSQL locks and JWT RBAC.",
                                  "requiredSkills": ["Java", "Spring Boot", "PostgreSQL"],
                                  "dependencies": ["TASK-201"],
                                  "persistToBacklog": false,
                                  "preferredProvider": "heuristic"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complexity").value("HIGH"))
                .andExpect(jsonPath("$.storyPoints").isNumber())
                .andExpect(jsonPath("$.estimatedHours").isNumber())
                .andExpect(jsonPath("$.risks").isArray());

        // 3. Upload TXT project abstract
        String abstractText = "Build a healthcare clinic portal where patients book appointments, doctors review records, administrators manage billing via Stripe, and email/SMS reminders are sent with role-based OAuth2 login and an analytics dashboard.";
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "clinic-portal.txt",
                "text/plain",
                abstractText.getBytes(StandardCharsets.UTF_8)
        );
        String uploadJson = mockMvc.perform(multipart("/api/projects/abstract/upload")
                        .file(file)
                        .param("projectName", "ClinicFlow Portal"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileType").value("TXT"))
                .andReturn().getResponse().getContentAsString();
        String abstractId = objectMapper.readTree(uploadJson).get("id").asText();

        // 4. Analyze abstract -> generates reviewable backlog (no employee allocation yet)
        String analyzeJson = mockMvc.perform(post("/api/projects/abstract/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"abstractId":"%s","totalProjectDurationWeeks":6,"sprintDurationWeeks":2,"bufferPercentage":15,"preferredProvider":"heuristic"}
                                """.formatted(abstractId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANALYZED"))
                .andExpect(jsonPath("$.generatedTasks").isArray())
                .andReturn().getResponse().getContentAsString();
        JsonNode tasks = objectMapper.readTree(analyzeJson).get("generatedTasks");
        String firstTaskId = tasks.get(0).get("id").asText();

        // 5. Approve all tasks + edit one task
        mockMvc.perform(put("/api/projects/abstracts/" + abstractId + "/tasks/" + firstTaskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"estimatedHours":8,"reviewStatus":"APPROVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/projects/abstracts/" + abstractId + "/approve-all"))
                .andExpect(status().isOk());

        // 6. Generate sprint from approved abstract tasks + weighted allocator
        String sprintJson = mockMvc.perform(post("/api/sprints/generate-from-abstract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"abstractId":"%s","durationWeeks":2,"bufferPercentage":15,"sprintName":"ClinicFlow Sprint 1"}
                                """.formatted(abstractId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("ClinicFlow Sprint 1"))
                .andExpect(jsonPath("$.allocations").isArray())
                .andReturn().getResponse().getContentAsString();
        String sprintId = objectMapper.readTree(sprintJson).get("id").asText();

        // 7. Predict sprint delay (transparent baseline)
        mockMvc.perform(post("/api/sprints/" + sprintId + "/predict-delay"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.delayProbability").isNumber())
                .andExpect(jsonPath("$.modelType").value("RULE_BASED_BASELINE"))
                .andExpect(jsonPath("$.riskFactors").isArray())
                .andExpect(jsonPath("$.recommendations").isArray());

        // 8. Verify analytics endpoints
        mockMvc.perform(get("/api/analytics/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSprints").isNumber())
                .andExpect(jsonPath("$.tasksByComplexity").isMap());

        mockMvc.perform(get("/api/analytics/employees")).andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/sprints")).andExpect(status().isOk());
        mockMvc.perform(get("/api/analytics/tasks")).andExpect(status().isOk());
        mockMvc.perform(get("/api/allocation/weights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skillWeight").value(0.4));
    }

    @Test
    void rejectsUnsupportedAbstractFileFormat() throws Exception {
        MockMultipartFile badFile = new MockMultipartFile("file", "bad.exe", "application/octet-stream", "MZ".getBytes());
        mockMvc.perform(multipart("/api/projects/abstract/upload").file(badFile))
                .andExpect(status().isBadRequest());
    }
}
