package com.sprintmind;

import com.sprintmind.config.AllocationProperties;
import com.sprintmind.dto.AllocationWeights;
import com.sprintmind.dto.BacklogItemDto;
import com.sprintmind.dto.EmployeeDto;
import com.sprintmind.dto.SkillEntry;
import com.sprintmind.service.EmployeeAllocationService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EmployeeAllocationServiceTest {

    private final EmployeeAllocationService service = new EmployeeAllocationService(new AllocationProperties());

    private List<EmployeeDto> sampleTeam() {
        return List.of(
                new EmployeeDto("E1", "Priya", "Backend Dev", "Senior", 20,
                        List.of(new SkillEntry("Java", "Expert"), new SkillEntry("Spring Boot", "Expert")), "#6366f1"),
                new EmployeeDto("E2", "Marcus", "Frontend Dev", "Senior", 20,
                        List.of(new SkillEntry("React", "Expert"), new SkillEntry("TypeScript", "Expert")), "#0ea5e9"),
                new EmployeeDto("E3", "Lucas", "Frontend Dev", "Junior", 20,
                        List.of(new SkillEntry("React", "Intermediate")), "#8b5cf6")
        );
    }

    @Test
    void assignsMatchingSkillsAndRespectsCapacityAndWeights() {
        List<BacklogItemDto> tasks = List.of(
                new BacklogItemDto("T1", "Spring API", "Build REST API", "High",
                        List.of("Java", "Spring Boot"), 10, 5, List.of(), "READY"),
                new BacklogItemDto("T2", "React Dashboard", "Build UI", "High",
                        List.of("React", "TypeScript"), 10, 5, List.of(), "READY")
        );

        EmployeeAllocationService.PlanOutcome outcome =
                service.allocateTasks(sampleTeam(), tasks, 10.0, AllocationWeights.defaults());

        assertEquals(2, outcome.allocations().size());
        assertTrue(outcome.unassignedTaskIds().isEmpty());

        var t1 = outcome.allocations().stream().filter(a -> a.taskId().equals("T1")).findFirst().orElseThrow();
        var t2 = outcome.allocations().stream().filter(a -> a.taskId().equals("T2")).findFirst().orElseThrow();
        assertEquals("E1", t1.employeeId());
        assertEquals("E2", t2.employeeId());
        assertEquals(100, t1.skillMatchScore());
        assertTrue(t1.scoreBreakdown().containsKey("skill"));
        assertTrue(t1.scoreBreakdown().containsKey("capacity"));
        assertTrue(t1.scoreBreakdown().containsKey("experience"));
        assertTrue(t1.scoreBreakdown().containsKey("balance"));
    }

    @Test
    void blocksZeroSkillMatchWhenMismatchDisallowed() {
        List<BacklogItemDto> tasks = List.of(
                new BacklogItemDto("T9", "Terraform Cloud Cluster", "Infra", "High",
                        List.of("Terraform", "Kubernetes"), 8, 5, List.of(), "READY")
        );

        AllocationWeights strict = new AllocationWeights(0.40, 0.30, 0.20, 0.10, false);
        var outcome = service.allocateTasks(sampleTeam(), tasks, 15.0, strict);

        assertTrue(outcome.allocations().isEmpty());
        assertEquals(List.of("T9"), outcome.unassignedTaskIds());
        assertTrue(outcome.riskFlags().stream().anyMatch(f -> f.type().equals("UNASSIGNED_TASK")));
    }

    @Test
    void preventsOverloadingEmployeeBeyondMaxCapacity() {
        List<BacklogItemDto> tasks = List.of(
                new BacklogItemDto("T1", "Heavy API 1", "", "High", List.of("Java"), 12, 8, List.of(), "READY"),
                new BacklogItemDto("T2", "Heavy API 2", "", "High", List.of("Java"), 12, 8, List.of(), "READY")
        );

        var outcome = service.allocateTasks(sampleTeam(), tasks, 10.0, AllocationWeights.defaults());
        double priyaTotal = outcome.allocations().stream()
                .filter(a -> a.employeeId().equals("E1"))
                .mapToDouble(EmployeeAllocationService.AllocationResult::estimatedHours).sum();

        assertTrue(priyaTotal <= 20.0, "Priya must not exceed 20h max capacity");
        assertEquals(1, outcome.unassignedTaskIds().size());
    }
}
