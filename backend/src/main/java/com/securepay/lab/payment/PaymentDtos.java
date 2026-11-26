package com.securepay.lab.payment;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PaymentDtos {
    private PaymentDtos() {}

    public static class InitiatePaymentRequest {
        @NotBlank
        private String orderReference;
        private String provider;

        // Capture any tampered client-supplied fields (amount, status, customerId, etc.)
        private final Map<String, Object> tamperedFields = new HashMap<>();

        @JsonAnySetter
        public void captureExtra(String key, Object value) {
            tamperedFields.put(key, value);
        }

        public String getOrderReference() { return orderReference; }
        public void setOrderReference(String orderReference) { this.orderReference = orderReference; }
        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public Map<String, Object> getTamperedFields() { return tamperedFields; }
    }

    public record InitiatePaymentResponse(
            Payment payment,
            boolean idempotentReplay,
            boolean tamperingDetected,
            String securityEventId,
            String message
    ) {}

    public static class VerifyPaymentRequest {
        @NotBlank
        private String paymentReference;
        private String gatewayOrderId;
        private String gatewayPaymentId;
        private String gatewaySignature;

        // Capture tampered fields such as client-supplied status="SUCCESS" or amount
        private final Map<String, Object> tamperedFields = new HashMap<>();

        @JsonAnySetter
        public void captureExtra(String key, Object value) {
            tamperedFields.put(key, value);
        }

        public String getPaymentReference() { return paymentReference; }
        public void setPaymentReference(String paymentReference) { this.paymentReference = paymentReference; }
        public String getGatewayOrderId() { return gatewayOrderId; }
        public void setGatewayOrderId(String gatewayOrderId) { this.gatewayOrderId = gatewayOrderId; }
        public String getGatewayPaymentId() { return gatewayPaymentId; }
        public void setGatewayPaymentId(String gatewayPaymentId) { this.gatewayPaymentId = gatewayPaymentId; }
        public String getGatewaySignature() { return gatewaySignature; }
        public void setGatewaySignature(String gatewaySignature) { this.gatewaySignature = gatewaySignature; }
        public Map<String, Object> getTamperedFields() { return tamperedFields; }
    }

    public record RefundRequest(
            @DecimalMin("0.01") BigDecimal amount,
            @NotBlank String reason
    ) {}

    public record PaymentDetailResponse(
            Payment payment,
            List<PaymentEvent> events,
            List<Refund> refunds
    ) {}

    public record PaymentReceiptResponse(
            String receiptNumber,
            String paymentReference,
            String orderReference,
            String customerCode,
            BigDecimal subtotalAmount,
            BigDecimal gstAmount,
            BigDecimal totalAmount,
            String currency,
            String provider,
            String gatewayPaymentId,
            String status,
            Instant paidAt
    ) {}
}
