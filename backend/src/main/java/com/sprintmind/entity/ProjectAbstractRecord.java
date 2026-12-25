package com.sprintmind.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "project_abstracts")
public class ProjectAbstractRecord {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "project_name", nullable = false, length = 180)
    private String projectName;

    @Column(name = "original_filename", length = 255)
    private String originalFilename;

    @Column(name = "file_type", nullable = false, length = 16)
    private String fileType = "PASTED"; // PDF | DOCX | TXT | PASTED

    @Column(name = "extracted_text", nullable = false, columnDefinition = "TEXT")
    private String extractedText;

    @Column(name = "character_count", nullable = false)
    private int characterCount = 0;

    @Column(nullable = false, length = 24)
    private String status = "UPLOADED"; // UPLOADED | ANALYZED | APPROVED | SPRINT_GENERATED

    @Column(name = "analysis_json", nullable = false, columnDefinition = "TEXT")
    private String analysisJson = "{}";

    @Column(name = "generated_tasks_json", nullable = false, columnDefinition = "TEXT")
    private String generatedTasksJson = "[]";

    @Column(name = "approved_task_ids_json", nullable = false, columnDefinition = "TEXT")
    private String approvedTaskIdsJson = "[]";

    @Column(name = "provider_used", length = 64)
    private String providerUsed;

    @Column(name = "model_used", length = 120)
    private String modelUsed;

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
    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
    public String getFileType() { return fileType; }
    public void setFileType(String fileType) { this.fileType = fileType; }
    public String getExtractedText() { return extractedText; }
    public void setExtractedText(String extractedText) { this.extractedText = extractedText; }
    public int getCharacterCount() { return characterCount; }
    public void setCharacterCount(int characterCount) { this.characterCount = characterCount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getAnalysisJson() { return analysisJson; }
    public void setAnalysisJson(String analysisJson) { this.analysisJson = analysisJson; }
    public String getGeneratedTasksJson() { return generatedTasksJson; }
    public void setGeneratedTasksJson(String generatedTasksJson) { this.generatedTasksJson = generatedTasksJson; }
    public String getApprovedTaskIdsJson() { return approvedTaskIdsJson; }
    public void setApprovedTaskIdsJson(String approvedTaskIdsJson) { this.approvedTaskIdsJson = approvedTaskIdsJson; }
    public String getProviderUsed() { return providerUsed; }
    public void setProviderUsed(String providerUsed) { this.providerUsed = providerUsed; }
    public String getModelUsed() { return modelUsed; }
    public void setModelUsed(String modelUsed) { this.modelUsed = modelUsed; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
