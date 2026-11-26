package com.securepay.lab.dpdp;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "retention_policies")
public class RetentionPolicy {
    @Id
    private UUID id;

    @Column(name = "data_category", nullable = false, unique = true, length = 64)
    private String dataCategory;

    @Column(name = "retention_days", nullable = false)
    private int retentionDays;

    @Column(name = "legal_basis", nullable = false, length = 255)
    private String legalBasis;

    @Column(name = "auto_delete_allowed", nullable = false)
    private boolean autoDeleteAllowed;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public String getDataCategory() { return dataCategory; }
    public void setDataCategory(String dataCategory) { this.dataCategory = dataCategory; }
    public int getRetentionDays() { return retentionDays; }
    public void setRetentionDays(int retentionDays) { this.retentionDays = retentionDays; }
    public String getLegalBasis() { return legalBasis; }
    public void setLegalBasis(String legalBasis) { this.legalBasis = legalBasis; }
    public boolean isAutoDeleteAllowed() { return autoDeleteAllowed; }
    public void setAutoDeleteAllowed(boolean autoDeleteAllowed) { this.autoDeleteAllowed = autoDeleteAllowed; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
