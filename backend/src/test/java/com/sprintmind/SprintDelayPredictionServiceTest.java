package com.sprintmind;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sprintmind.dto.EmployeeDto;
import com.sprintmind.entity.Sprint;
import com.sprintmind.entity.TaskAllocation;
import com.sprintmind.repository.BacklogItemRepository;
import com.sprintmind.repository.SprintPredictionRepository;
import com.sprintmind.repository.SprintRepository;
import com.sprintmind.service.BacklogService;
import com.sprintmind.service.EmployeeService;
import com.sprintmind.service.SprintDelayPredictionService;
import com.sprintmind.service.SprintService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SprintDelayPredictionServiceTest {

    private SprintDelayPredictionService buildService() {
        EmployeeService empService = Mockito.mock(EmployeeService.class);
        Mockito.when(empService.findAll()).thenReturn(List.of(
                new EmployeeDto("E1", "Priya", "Backend Dev", "Senior", 20, List.of(), "#6366f1")
        ));
        SprintRepository sprintRepo = Mockito.mock(SprintRepository.class);
        Mockito.when(sprintRepo.findAll()).thenReturn(List.of());
        BacklogItemRepository backlogRepo = Mockito.mock(BacklogItemRepository.class);
        Mockito.when(backlogRepo.findById(Mockito.anyString())).thenReturn(java.util.Optional.empty());
        ObjectMapper mapper = new ObjectMapper();
        return new SprintDelayPredictionService(
                Mockito.mock(SprintService.class),
                sprintRepo,
                Mockito.mock(SprintPredictionRepository.class),
                empService,
                backlogRepo,
                new BacklogService(backlogRepo, mapper),
                mapper
        );
    }

    @Test
    void detectsHighRiskWithBlockedTasksAndOverload() {
        Sprint s = new Sprint();
        s.setId("SPR-1");
        s.setName("Risky Sprint");
        s.setDurationWeeks(2);
        s.setTotalTeamCapacity(20);
        s.setEffectiveCapacity(17);
        s.setStartDate(LocalDate.now().minusDays(8));
        s.setTargetEndDate(LocalDate.now().plusDays(2));

        TaskAllocation a1 = new TaskAllocation();
        a1.setId("A1"); a1.setBacklogItemId("T1"); a1.setAssignedEmployeeId("E1");
        a1.setEstimatedHours(14); a1.setStatus("IN_PROGRESS"); a1.setBlocked(true);

        TaskAllocation a2 = new TaskAllocation();
        a2.setId("A2"); a2.setBacklogItemId("T2"); a2.setAssignedEmployeeId("E1");
        a2.setEstimatedHours(12); a2.setStatus("TODO"); a2.setDelayed(true);

        s.setAllocations(List.of(a1, a2));

        var pred = buildService().computePrediction(s);
        assertEquals("HIGH", pred.riskLevel());
        assertEquals("AT_RISK", pred.predictedStatus());
        assertTrue(pred.delayProbability() >= 65);
        assertEquals("RULE_BASED_BASELINE", pred.modelType());
        assertFalse(pred.riskFactors().isEmpty());
        assertFalse(pred.recommendations().isEmpty());
    }

    @Test
    void reportsLowRiskWhenAllTasksDone() {
        Sprint s = new Sprint();
        s.setId("SPR-DONE");
        s.setName("Done Sprint");
        s.setDurationWeeks(2);
        s.setTotalTeamCapacity(20);
        s.setEffectiveCapacity(17);

        TaskAllocation a1 = new TaskAllocation();
        a1.setId("A1"); a1.setBacklogItemId("T1"); a1.setAssignedEmployeeId("E1");
        a1.setEstimatedHours(10); a1.setStatus("DONE");
        s.setAllocations(List.of(a1));

        var pred = buildService().computePrediction(s);
        assertEquals("LOW", pred.riskLevel());
        assertEquals("ON_TRACK", pred.predictedStatus());
        assertTrue(pred.delayProbability() < 20);
    }
}
