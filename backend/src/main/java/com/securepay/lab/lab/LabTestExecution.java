package com.securepay.lab.lab;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lab_test_executions")
public class LabTestExecution {
    @Id
    private UUID id;

    @Column(name = "execution_reference", nullable = false, unique = true, length = 40)
    private String executionReference;

    @Column(name = "executed_by")
    private UUID executedBy;

    @Column(name = "test_code", nullable = false, length = 64)
    private String testCode;

    @Column(name = "test_name", nullable = false, length = 160)
    private String testName;

    @Column(nullable = false, length = 32)
    private String mode;

    @Column(name = "original_request_json", columnDefinition = "TEXT")
    private String originalRequestJson;

    @Column(name = "modified_request_json", columnDefinition = "TEXT")
    private String modifiedRequestJson;

    @Column(name = "actual_http_status", nullable = false)
    private int actualHttpStatus;

    @Column(name = "actual_response_json", columnDefinition = "TEXT")
    private String actualResponseJson;

    @Column(name = "validation_result", nullable = false, length = 255)
    private String validationResult;

    @Column(name = "security_event_ref", length = 40)
    private String securityEventRef;

    @Column(nullable = false)
    private boolean passed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        if (executionReference == null) executionReference = "LAB-" + id.toString().substring(0, 8).toUpperCase();
        if (createdAt == null) createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getExecutionReference() { return executionReference; }
    public UUID getExecutedBy() { return executedBy; }
    public void setExecutedBy(UUID executedBy) { this.executedBy = executedBy; }
    public String getTestCode() { return testCode; }
    public void setTestCode(String testCode) { this.testCode = testCode; }
    public String getTestName() { return testName; }
    public void setTestName(String testName) { this.testName = testName; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getOriginalRequestJson() { return originalRequestJson; }
    public void setOriginalRequestJson(String originalRequestJson) { this.originalRequestJson = originalRequestJson; }
    public String getModifiedRequestJson() { return modifiedRequestJson; }
    public void setModifiedRequestJson(String modifiedRequestJson) { this.modifiedRequestJson = modifiedRequestJson; }
    public int getActualHttpStatus() { return actualHttpStatus; }
    public void setActualHttpStatus(int actualHttpStatus) { this.actualHttpStatus = actualHttpStatus; }
    public String getActualResponseJson() { return actualResponseJson; }
    public void setActualResponseJson(String actualResponseJson) { this.actualResponseJson = actualResponseJson; }
    public String getValidationResult() { return validationResult; }
    public void setValidationResult(String validationResult) { this.validationResult = validationResult; }
    public String getSecurityEventRef() { return securityEventRef; }
    public void setSecurityEventRef(String securityEventRef) { this.securityEventRef = securityEventRef; }
    public boolean isPassed() { return passed; }
    public void setPassed(boolean passed) { this.passed = passed; }
    public Instant getCreatedAt() { return createdAt; }
}
