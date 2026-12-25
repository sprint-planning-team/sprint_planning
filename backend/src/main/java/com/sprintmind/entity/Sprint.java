package com.sprintmind.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sprints")
public class Sprint {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String goal;

    @Column(name = "duration_weeks", nullable = false)
    private int durationWeeks = 2;

    @Column(name = "buffer_percentage", nullable = false)
    private double bufferPercentage = 15.0;

    @Column(name = "total_team_capacity", nullable = false)
    private double totalTeamCapacity = 0.0;

    @Column(name = "effective_capacity", nullable = false)
    private double effectiveCapacity = 0.0;

    @Column(name = "total_allocated_hours", nullable = false)
    private double totalAllocatedHours = 0.0;

    @Column(name = "total_story_points", nullable = false)
    private int totalStoryPoints = 0;

    @Column(nullable = false, length = 24)
    private String status = "ACTIVE"; // PLANNED, ACTIVE, COMPLETED, DELAYED

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "target_end_date")
    private LocalDate targetEndDate;

    @Column(name = "actual_end_date")
    private LocalDate actualEndDate;

    @Column(name = "completed_story_points", nullable = false)
    private int completedStoryPoints = 0;

    @Column(name = "actual_hours_total")
    private Double actualHoursTotal;

    @Column(name = "ai_provider_used", nullable = false, length = 64)
    private String aiProviderUsed = "heuristic";

    @Column(name = "ai_model_used", nullable = false, length = 120)
    private String aiModelUsed = "deterministic-matcher-v1";

    @Column(name = "ai_summary", columnDefinition = "TEXT")
    private String aiSummary = "";

    @Column(name = "unassigned_tasks_json", nullable = false, columnDefinition = "TEXT")
    private String unassignedTasksJson = "[]";

    @Column(name = "risk_flags_json", nullable = false, columnDefinition = "TEXT")
    private String riskFlagsJson = "[]";

    @Column(name = "raw_prompt", columnDefinition = "TEXT")
    private String rawPrompt = "";

    @Column(name = "raw_ai_response", columnDefinition = "TEXT")
    private String rawAiResponse = "";

    @Column(name = "selected_employee_ids_json", nullable = false, columnDefinition = "TEXT")
    private String selectedEmployeeIdsJson = "[]";

    @OneToMany(mappedBy = "sprint", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<TaskAllocation> allocations = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getGoal() { return goal; }
    public void setGoal(String goal) { this.goal = goal; }
    public int getDurationWeeks() { return durationWeeks; }
    public void setDurationWeeks(int durationWeeks) { this.durationWeeks = durationWeeks; }
    public double getBufferPercentage() { return bufferPercentage; }
    public void setBufferPercentage(double bufferPercentage) { this.bufferPercentage = bufferPercentage; }
    public double getTotalTeamCapacity() { return totalTeamCapacity; }
    public void setTotalTeamCapacity(double totalTeamCapacity) { this.totalTeamCapacity = totalTeamCapacity; }
    public double getEffectiveCapacity() { return effectiveCapacity; }
    public void setEffectiveCapacity(double effectiveCapacity) { this.effectiveCapacity = effectiveCapacity; }
    public double getTotalAllocatedHours() { return totalAllocatedHours; }
    public void setTotalAllocatedHours(double totalAllocatedHours) { this.totalAllocatedHours = totalAllocatedHours; }
    public int getTotalStoryPoints() { return totalStoryPoints; }
    public void setTotalStoryPoints(int totalStoryPoints) { this.totalStoryPoints = totalStoryPoints; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getTargetEndDate() { return targetEndDate; }
    public void setTargetEndDate(LocalDate targetEndDate) { this.targetEndDate = targetEndDate; }
    public LocalDate getActualEndDate() { return actualEndDate; }
    public void setActualEndDate(LocalDate actualEndDate) { this.actualEndDate = actualEndDate; }
    public int getCompletedStoryPoints() { return completedStoryPoints; }
    public void setCompletedStoryPoints(int completedStoryPoints) { this.completedStoryPoints = completedStoryPoints; }
    public Double getActualHoursTotal() { return actualHoursTotal; }
    public void setActualHoursTotal(Double actualHoursTotal) { this.actualHoursTotal = actualHoursTotal; }
    public String getAiProviderUsed() { return aiProviderUsed; }
    public void setAiProviderUsed(String aiProviderUsed) { this.aiProviderUsed = aiProviderUsed; }
    public String getAiModelUsed() { return aiModelUsed; }
    public void setAiModelUsed(String aiModelUsed) { this.aiModelUsed = aiModelUsed; }
    public String getAiSummary() { return aiSummary; }
    public void setAiSummary(String aiSummary) { this.aiSummary = aiSummary; }
    public String getUnassignedTasksJson() { return unassignedTasksJson; }
    public void setUnassignedTasksJson(String unassignedTasksJson) { this.unassignedTasksJson = unassignedTasksJson; }
    public String getRiskFlagsJson() { return riskFlagsJson; }
    public void setRiskFlagsJson(String riskFlagsJson) { this.riskFlagsJson = riskFlagsJson; }
    public String getRawPrompt() { return rawPrompt; }
    public void setRawPrompt(String rawPrompt) { this.rawPrompt = rawPrompt; }
    public String getRawAiResponse() { return rawAiResponse; }
    public void setRawAiResponse(String rawAiResponse) { this.rawAiResponse = rawAiResponse; }
    public String getSelectedEmployeeIdsJson() { return selectedEmployeeIdsJson; }
    public void setSelectedEmployeeIdsJson(String selectedEmployeeIdsJson) { this.selectedEmployeeIdsJson = selectedEmployeeIdsJson; }
    public List<TaskAllocation> getAllocations() { return allocations; }
    public void setAllocations(List<TaskAllocation> allocations) { this.allocations = allocations; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
