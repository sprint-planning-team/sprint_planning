package com.sprintmind.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "sprint_predictions")
public class SprintPredictionRecord {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "sprint_id", nullable = false, length = 64)
    private String sprintId;

    @Column(name = "delay_probability", nullable = false)
    private int delayProbability;

    @Column(name = "risk_level", nullable = false, length = 16)
    private String riskLevel; // LOW | MEDIUM | HIGH

    @Column(name = "predicted_status", nullable = false, length = 24)
    private String predictedStatus; // ON_TRACK | WATCH | AT_RISK | DELAYED

    @Column(name = "expected_completion_date")
    private LocalDate expectedCompletionDate;

    @Column(name = "model_type", nullable = false, length = 48)
    private String modelType = "RULE_BASED_BASELINE";

    @Column(name = "risk_factors_json", nullable = false, columnDefinition = "TEXT")
    private String riskFactorsJson = "[]";

    @Column(name = "recommendations_json", nullable = false, columnDefinition = "TEXT")
    private String recommendationsJson = "[]";

    @Column(name = "metrics_snapshot_json", nullable = false, columnDefinition = "TEXT")
    private String metricsSnapshotJson = "{}";

    @Column(nullable = false, columnDefinition = "TEXT")
    private String explanation = "";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSprintId() { return sprintId; }
    public void setSprintId(String sprintId) { this.sprintId = sprintId; }
    public int getDelayProbability() { return delayProbability; }
    public void setDelayProbability(int delayProbability) { this.delayProbability = delayProbability; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getPredictedStatus() { return predictedStatus; }
    public void setPredictedStatus(String predictedStatus) { this.predictedStatus = predictedStatus; }
    public LocalDate getExpectedCompletionDate() { return expectedCompletionDate; }
    public void setExpectedCompletionDate(LocalDate expectedCompletionDate) { this.expectedCompletionDate = expectedCompletionDate; }
    public String getModelType() { return modelType; }
    public void setModelType(String modelType) { this.modelType = modelType; }
    public String getRiskFactorsJson() { return riskFactorsJson; }
    public void setRiskFactorsJson(String riskFactorsJson) { this.riskFactorsJson = riskFactorsJson; }
    public String getRecommendationsJson() { return recommendationsJson; }
    public void setRecommendationsJson(String recommendationsJson) { this.recommendationsJson = recommendationsJson; }
    public String getMetricsSnapshotJson() { return metricsSnapshotJson; }
    public void setMetricsSnapshotJson(String metricsSnapshotJson) { this.metricsSnapshotJson = metricsSnapshotJson; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
