package com.sprintmind.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "task_allocations",
    uniqueConstraints = @UniqueConstraint(name = "uq_sprint_backlog_item", columnNames = {"sprint_id", "backlog_item_id"})
)
public class TaskAllocation {

    @Id
    @Column(length = 64)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sprint_id", nullable = false)
    private Sprint sprint;

    @Column(name = "backlog_item_id", nullable = false, length = 64)
    private String backlogItemId;

    @Column(name = "assigned_employee_id", length = 64)
    private String assignedEmployeeId;

    @Column(name = "estimated_hours", nullable = false)
    private double estimatedHours;

    @Column(name = "actual_hours")
    private Double actualHours;

    @Column(name = "story_points", nullable = false)
    private int storyPoints = 0;

    @Column(name = "allocation_reason", nullable = false, columnDefinition = "TEXT")
    private String allocationReason;

    @Column(name = "skill_match_score", nullable = false)
    private int skillMatchScore = 0;

    @Column(name = "allocation_score", nullable = false)
    private double allocationScore = 0.0;

    @Column(name = "score_breakdown_json", nullable = false, columnDefinition = "TEXT")
    private String scoreBreakdownJson = "{}";

    @Column(nullable = false, length = 24)
    private String status = "TODO"; // TODO, IN_PROGRESS, REVIEW, DONE

    @Column(nullable = false)
    private boolean blocked = false;

    @Column(nullable = false)
    private boolean delayed = false;

    @Column(name = "manually_overridden", nullable = false)
    private boolean manuallyOverridden = false;

    @Column(name = "previous_employee_id", length = 64)
    private String previousEmployeeId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Sprint getSprint() { return sprint; }
    public void setSprint(Sprint sprint) { this.sprint = sprint; }
    public String getBacklogItemId() { return backlogItemId; }
    public void setBacklogItemId(String backlogItemId) { this.backlogItemId = backlogItemId; }
    public String getAssignedEmployeeId() { return assignedEmployeeId; }
    public void setAssignedEmployeeId(String assignedEmployeeId) { this.assignedEmployeeId = assignedEmployeeId; }
    public double getEstimatedHours() { return estimatedHours; }
    public void setEstimatedHours(double estimatedHours) { this.estimatedHours = estimatedHours; }
    public Double getActualHours() { return actualHours; }
    public void setActualHours(Double actualHours) { this.actualHours = actualHours; }
    public int getStoryPoints() { return storyPoints; }
    public void setStoryPoints(int storyPoints) { this.storyPoints = storyPoints; }
    public String getAllocationReason() { return allocationReason; }
    public void setAllocationReason(String allocationReason) { this.allocationReason = allocationReason; }
    public int getSkillMatchScore() { return skillMatchScore; }
    public void setSkillMatchScore(int skillMatchScore) { this.skillMatchScore = skillMatchScore; }
    public double getAllocationScore() { return allocationScore; }
    public void setAllocationScore(double allocationScore) { this.allocationScore = allocationScore; }
    public String getScoreBreakdownJson() { return scoreBreakdownJson; }
    public void setScoreBreakdownJson(String scoreBreakdownJson) { this.scoreBreakdownJson = scoreBreakdownJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isBlocked() { return blocked; }
    public void setBlocked(boolean blocked) { this.blocked = blocked; }
    public boolean isDelayed() { return delayed; }
    public void setDelayed(boolean delayed) { this.delayed = delayed; }
    public boolean isManuallyOverridden() { return manuallyOverridden; }
    public void setManuallyOverridden(boolean manuallyOverridden) { this.manuallyOverridden = manuallyOverridden; }
    public String getPreviousEmployeeId() { return previousEmployeeId; }
    public void setPreviousEmployeeId(String previousEmployeeId) { this.previousEmployeeId = previousEmployeeId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
