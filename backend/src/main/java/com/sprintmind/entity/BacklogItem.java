package com.sprintmind.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "backlog_items")
public class BacklogItem {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description = "";

    @Column(nullable = false, length = 16)
    private String priority; // High, Medium, Low

    @Column(name = "required_skills_json", nullable = false, columnDefinition = "TEXT")
    private String requiredSkillsJson = "[]";

    @Column(name = "estimated_hours", nullable = false)
    private double estimatedHours;

    @Column(name = "story_points", nullable = false)
    private int storyPoints = 3;

    @Column(name = "dependencies_json", nullable = false, columnDefinition = "TEXT")
    private String dependenciesJson = "[]";

    @Column(nullable = false, length = 24)
    private String status = "READY"; // READY, PLANNED, IN_PROGRESS, DONE

    @Column(length = 16)
    private String complexity = "MEDIUM"; // LOW, MEDIUM, HIGH

    @Column(name = "ai_estimated_complexity", length = 16)
    private String aiEstimatedComplexity;

    @Column(name = "ai_estimated_story_points")
    private Integer aiEstimatedStoryPoints;

    @Column(name = "ai_estimated_hours")
    private Double aiEstimatedHours;

    @Column(name = "ai_estimation_reason", columnDefinition = "TEXT")
    private String aiEstimationReason;

    @Column(name = "ai_risks_json", nullable = false, columnDefinition = "TEXT")
    private String aiRisksJson = "[]";

    @Column(name = "estimate_manually_overridden", nullable = false)
    private boolean estimateManuallyOverridden = false;

    @Column(name = "estimate_approved", nullable = false)
    private boolean estimateApproved = false;

    @Column(name = "actual_hours")
    private Double actualHours;

    @Column(name = "source_abstract_id", length = 64)
    private String sourceAbstractId;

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
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getRequiredSkillsJson() { return requiredSkillsJson; }
    public void setRequiredSkillsJson(String requiredSkillsJson) { this.requiredSkillsJson = requiredSkillsJson; }
    public double getEstimatedHours() { return estimatedHours; }
    public void setEstimatedHours(double estimatedHours) { this.estimatedHours = estimatedHours; }
    public int getStoryPoints() { return storyPoints; }
    public void setStoryPoints(int storyPoints) { this.storyPoints = storyPoints; }
    public String getDependenciesJson() { return dependenciesJson; }
    public void setDependenciesJson(String dependenciesJson) { this.dependenciesJson = dependenciesJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getComplexity() { return complexity; }
    public void setComplexity(String complexity) { this.complexity = complexity; }
    public String getAiEstimatedComplexity() { return aiEstimatedComplexity; }
    public void setAiEstimatedComplexity(String aiEstimatedComplexity) { this.aiEstimatedComplexity = aiEstimatedComplexity; }
    public Integer getAiEstimatedStoryPoints() { return aiEstimatedStoryPoints; }
    public void setAiEstimatedStoryPoints(Integer aiEstimatedStoryPoints) { this.aiEstimatedStoryPoints = aiEstimatedStoryPoints; }
    public Double getAiEstimatedHours() { return aiEstimatedHours; }
    public void setAiEstimatedHours(Double aiEstimatedHours) { this.aiEstimatedHours = aiEstimatedHours; }
    public String getAiEstimationReason() { return aiEstimationReason; }
    public void setAiEstimationReason(String aiEstimationReason) { this.aiEstimationReason = aiEstimationReason; }
    public String getAiRisksJson() { return aiRisksJson; }
    public void setAiRisksJson(String aiRisksJson) { this.aiRisksJson = aiRisksJson; }
    public boolean isEstimateManuallyOverridden() { return estimateManuallyOverridden; }
    public void setEstimateManuallyOverridden(boolean estimateManuallyOverridden) { this.estimateManuallyOverridden = estimateManuallyOverridden; }
    public boolean isEstimateApproved() { return estimateApproved; }
    public void setEstimateApproved(boolean estimateApproved) { this.estimateApproved = estimateApproved; }
    public Double getActualHours() { return actualHours; }
    public void setActualHours(Double actualHours) { this.actualHours = actualHours; }
    public String getSourceAbstractId() { return sourceAbstractId; }
    public void setSourceAbstractId(String sourceAbstractId) { this.sourceAbstractId = sourceAbstractId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
