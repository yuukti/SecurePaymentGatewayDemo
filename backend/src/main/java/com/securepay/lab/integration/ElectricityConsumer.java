package com.securepay.lab.integration;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "electricity_consumers")
public class ElectricityConsumer {
    @Id
    private UUID id;

    @Column(name = "account_number", nullable = false, unique = true, length = 20)
    private String accountNumber;

    @Column(name = "discom_code", nullable = false, length = 16)
    private String discomCode;

    @Column(name = "discom_name", nullable = false, length = 160)
    private String discomName;

    @Column(name = "division_name", nullable = false, length = 120)
    private String divisionName;

    @Column(name = "subdivision_name", nullable = false, length = 120)
    private String subdivisionName;

    @Column(name = "consumer_name", nullable = false, length = 160)
    private String consumerName;

    @Column(nullable = false, length = 24)
    private String mobile;

    @Column(nullable = false, length = 160)
    private String email;

    @Column(name = "tariff_category", nullable = false, length = 64)
    private String tariffCategory;

    @Column(name = "sanctioned_load_kw", nullable = false, precision = 6, scale = 2)
    private BigDecimal sanctionedLoadKw;

    @Column(name = "meter_type", nullable = false, length = 16)
    private String meterType; // POSTPAID | PREPAID

    @Column(name = "meter_number", nullable = false, unique = true, length = 40)
    private String meterNumber;

    @Column(name = "bill_number", length = 48)
    private String billNumber;

    @Column(name = "billing_cycle", length = 16)
    private String billingCycle;

    @Column(name = "units_consumed_kwh")
    private Integer unitsConsumedKwh;

    @Column(name = "bill_amount", precision = 12, scale = 2)
    private BigDecimal billAmount;

    @Column(name = "late_payment_surcharge", nullable = false, precision = 12, scale = 2)
    private BigDecimal latePaymentSurcharge = BigDecimal.ZERO;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "bill_status", length = 24)
    private String billStatus; // UNPAID | PAID

    @Column(name = "current_balance", precision = 12, scale = 2)
    private BigDecimal currentBalance;

    @Column(name = "min_recharge_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal minRechargeAmount = new BigDecimal("100.00");

    @Column(name = "max_recharge_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal maxRechargeAmount = new BigDecimal("50000.00");

    @Column(name = "last_sts_token", length = 40)
    private String lastStsToken;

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
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
    public String getDiscomCode() { return discomCode; }
    public void setDiscomCode(String discomCode) { this.discomCode = discomCode; }
    public String getDiscomName() { return discomName; }
    public void setDiscomName(String discomName) { this.discomName = discomName; }
    public String getDivisionName() { return divisionName; }
    public void setDivisionName(String divisionName) { this.divisionName = divisionName; }
    public String getSubdivisionName() { return subdivisionName; }
    public void setSubdivisionName(String subdivisionName) { this.subdivisionName = subdivisionName; }
    public String getConsumerName() { return consumerName; }
    public void setConsumerName(String consumerName) { this.consumerName = consumerName; }
    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getTariffCategory() { return tariffCategory; }
    public void setTariffCategory(String tariffCategory) { this.tariffCategory = tariffCategory; }
    public BigDecimal getSanctionedLoadKw() { return sanctionedLoadKw; }
    public void setSanctionedLoadKw(BigDecimal sanctionedLoadKw) { this.sanctionedLoadKw = sanctionedLoadKw; }
    public String getMeterType() { return meterType; }
    public void setMeterType(String meterType) { this.meterType = meterType; }
    public String getMeterNumber() { return meterNumber; }
    public void setMeterNumber(String meterNumber) { this.meterNumber = meterNumber; }
    public String getBillNumber() { return billNumber; }
    public void setBillNumber(String billNumber) { this.billNumber = billNumber; }
    public String getBillingCycle() { return billingCycle; }
    public void setBillingCycle(String billingCycle) { this.billingCycle = billingCycle; }
    public Integer getUnitsConsumedKwh() { return unitsConsumedKwh; }
    public void setUnitsConsumedKwh(Integer unitsConsumedKwh) { this.unitsConsumedKwh = unitsConsumedKwh; }
    public BigDecimal getBillAmount() { return billAmount; }
    public void setBillAmount(BigDecimal billAmount) { this.billAmount = billAmount; }
    public BigDecimal getLatePaymentSurcharge() { return latePaymentSurcharge; }
    public void setLatePaymentSurcharge(BigDecimal latePaymentSurcharge) { this.latePaymentSurcharge = latePaymentSurcharge; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public String getBillStatus() { return billStatus; }
    public void setBillStatus(String billStatus) { this.billStatus = billStatus; }
    public BigDecimal getCurrentBalance() { return currentBalance; }
    public void setCurrentBalance(BigDecimal currentBalance) { this.currentBalance = currentBalance; }
    public BigDecimal getMinRechargeAmount() { return minRechargeAmount; }
    public void setMinRechargeAmount(BigDecimal minRechargeAmount) { this.minRechargeAmount = minRechargeAmount; }
    public BigDecimal getMaxRechargeAmount() { return maxRechargeAmount; }
    public void setMaxRechargeAmount(BigDecimal maxRechargeAmount) { this.maxRechargeAmount = maxRechargeAmount; }
    public String getLastStsToken() { return lastStsToken; }
    public void setLastStsToken(String lastStsToken) { this.lastStsToken = lastStsToken; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
