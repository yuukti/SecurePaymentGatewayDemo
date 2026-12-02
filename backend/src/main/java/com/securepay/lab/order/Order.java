package com.securepay.lab.order;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {
    @Id
    private UUID id;

    @Column(name = "order_reference", nullable = false, unique = true, length = 40)
    private String orderReference;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "customer_code", nullable = false, length = 32)
    private String customerCode;

    @Column(name = "subtotal_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotalAmount;

    @Column(name = "gst_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal gstAmount;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(nullable = false, length = 32)
    private String status = "CREATED";

    @Column(name = "external_client_id", length = 64)
    private String externalClientId;

    @Column(name = "consumer_account_number", length = 20)
    private String consumerAccountNumber;

    @Column(name = "discom_code", length = 16)
    private String discomCode;

    @Column(name = "meter_type", length = 16)
    private String meterType;

    @Column(name = "tax_breakdown_json", columnDefinition = "TEXT")
    private String taxBreakdownJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<OrderItem> items = new ArrayList<>();

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) id = UUID.randomUUID();
        if (orderReference == null) orderReference = "ORD-" + id.toString().substring(0, 8).toUpperCase();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getOrderReference() { return orderReference; }
    public UUID getCustomerId() { return customerId; }
    public void setCustomerId(UUID customerId) { this.customerId = customerId; }
    public String getCustomerCode() { return customerCode; }
    public void setCustomerCode(String customerCode) { this.customerCode = customerCode; }
    public BigDecimal getSubtotalAmount() { return subtotalAmount; }
    public void setSubtotalAmount(BigDecimal subtotalAmount) { this.subtotalAmount = subtotalAmount; }
    public BigDecimal getGstAmount() { return gstAmount; }
    public void setGstAmount(BigDecimal gstAmount) { this.gstAmount = gstAmount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getExternalClientId() { return externalClientId; }
    public void setExternalClientId(String externalClientId) { this.externalClientId = externalClientId; }
    public String getConsumerAccountNumber() { return consumerAccountNumber; }
    public void setConsumerAccountNumber(String consumerAccountNumber) { this.consumerAccountNumber = consumerAccountNumber; }
    public String getDiscomCode() { return discomCode; }
    public void setDiscomCode(String discomCode) { this.discomCode = discomCode; }
    public String getMeterType() { return meterType; }
    public void setMeterType(String meterType) { this.meterType = meterType; }
    public String getTaxBreakdownJson() { return taxBreakdownJson; }
    public void setTaxBreakdownJson(String taxBreakdownJson) { this.taxBreakdownJson = taxBreakdownJson; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<OrderItem> getItems() { return items; }
    public void addItem(OrderItem item) {
        item.setOrder(this);
        this.items.add(item);
    }
}
