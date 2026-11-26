package com.securepay.lab.product;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pricing_history")
public class PricingHistory {
    @Id
    private UUID id;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "old_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal oldPrice;

    @Column(name = "new_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal newPrice;

    @Column(name = "old_gst_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal oldGstPercentage;

    @Column(name = "new_gst_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal newGstPercentage;

    @Column(name = "changed_by")
    private UUID changedBy;

    @Column(name = "change_reason", length = 255)
    private String changeReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getProductId() { return productId; }
    public void setProductId(UUID productId) { this.productId = productId; }
    public BigDecimal getOldPrice() { return oldPrice; }
    public void setOldPrice(BigDecimal oldPrice) { this.oldPrice = oldPrice; }
    public BigDecimal getNewPrice() { return newPrice; }
    public void setNewPrice(BigDecimal newPrice) { this.newPrice = newPrice; }
    public BigDecimal getOldGstPercentage() { return oldGstPercentage; }
    public void setOldGstPercentage(BigDecimal oldGstPercentage) { this.oldGstPercentage = oldGstPercentage; }
    public BigDecimal getNewGstPercentage() { return newGstPercentage; }
    public void setNewGstPercentage(BigDecimal newGstPercentage) { this.newGstPercentage = newGstPercentage; }
    public UUID getChangedBy() { return changedBy; }
    public void setChangedBy(UUID changedBy) { this.changedBy = changedBy; }
    public String getChangeReason() { return changeReason; }
    public void setChangeReason(String changeReason) { this.changeReason = changeReason; }
    public Instant getCreatedAt() { return createdAt; }
}
