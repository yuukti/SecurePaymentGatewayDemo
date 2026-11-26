package com.securepay.lab.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.lab.audit.AuditService;
import com.securepay.lab.audit.SecurityEvent;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.common.MoneyUtils;
import com.securepay.lab.order.Order;
import com.securepay.lab.order.OrderRepository;
import com.securepay.lab.security.AuthenticatedUser;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentEventRepository paymentEventRepository;
    private final RefundRepository refundRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final OrderRepository orderRepository;
    private final PaymentGatewayProvider gatewayProvider;
    private final AuditService auditService;
    private final MeterRegistry meterRegistry;
    private final ObjectMapper objectMapper;

    public PaymentService(PaymentRepository paymentRepository,
                          PaymentEventRepository paymentEventRepository,
                          RefundRepository refundRepository,
                          IdempotencyRecordRepository idempotencyRecordRepository,
                          OrderRepository orderRepository,
                          PaymentGatewayProvider gatewayProvider,
                          AuditService auditService,
                          MeterRegistry meterRegistry,
                          ObjectMapper objectMapper) {
        this.paymentRepository = paymentRepository;
        this.paymentEventRepository = paymentEventRepository;
        this.refundRepository = refundRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.orderRepository = orderRepository;
        this.gatewayProvider = gatewayProvider;
        this.auditService = auditService;
        this.meterRegistry = meterRegistry;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PaymentDtos.InitiatePaymentResponse initiatePayment(AuthenticatedUser principal,
                                                               String idempotencyKey,
                                                               PaymentDtos.InitiatePaymentRequest req,
                                                               String ip) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new AppExceptions.BadRequestException("A valid Idempotency-Key header is required.");
        }

        // 1. Replay / Idempotency protection
        Optional<Payment> existingByKey = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existingByKey.isPresent()) {
            Payment existing = existingByKey.get();
            if (!principal.isAdmin() && !existing.getCustomerId().equals(principal.getId())) {
                SecurityEvent ev = auditService.recordSecurityEvent(
                        principal.getId(), principal.getUserCode(), "IDOR_ATTEMPT", "HIGH",
                        "/api/v1/payments/initiate", "POST", 403, ip, "BLOCKED",
                        "Attempted replay using another customer's idempotency key."
                );
                throw new AppExceptions.ForbiddenAccessException("Idempotency key belongs to another customer.", ev.getEventReference());
            }
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "REPLAY_DETECTED", "MEDIUM",
                    "/api/v1/payments/initiate", "POST", 200, ip, "BLOCKED",
                    "Duplicate payment initiation blocked via Idempotency-Key=" + idempotencyKey +
                            "; returned existing payment " + existing.getPaymentReference()
            );
            return new PaymentDtos.InitiatePaymentResponse(
                    existing, true, false, ev.getEventReference(),
                    "Idempotent replay detected: existing payment returned without creating a duplicate charge."
            );
        }

        // 2. Detect spoofed customer identity
        Object spoofedCust = req.getTamperedFields().getOrDefault("customerId", req.getTamperedFields().get("customerCode"));
        if (spoofedCust != null && !spoofedCust.toString().equalsIgnoreCase(principal.getUserCode())
                && !spoofedCust.toString().equalsIgnoreCase(principal.getId().toString())) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "IDENTITY_MANIPULATION", "HIGH",
                    "/api/v1/payments/initiate", "POST", 403, ip, "BLOCKED",
                    "Client attempted payment initiation with spoofed customerId=" + spoofedCust
            );
            throw new AppExceptions.ForbiddenAccessException(
                    "Customer identity cannot be overridden from client payload.", ev.getEventReference());
        }

        // 3. Load authoritative order and validate ownership
        Order order = orderRepository.findByOrderReference(req.getOrderReference())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Order not found: " + req.getOrderReference()));

        if (!principal.isAdmin() && !order.getCustomerId().equals(principal.getId())) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "IDOR_ATTEMPT", "HIGH",
                    "/api/v1/payments/initiate", "POST", 403, ip, "BLOCKED",
                    "Customer " + principal.getUserCode() + " attempted to pay for order " + order.getOrderReference() +
                            " owned by " + order.getCustomerCode()
            );
            throw new AppExceptions.ForbiddenAccessException("Access denied: cannot initiate payment for another customer's order.", ev.getEventReference());
        }

        if ("PAID".equals(order.getStatus())) {
            throw new AppExceptions.ConflictException("Order " + order.getOrderReference() + " is already paid.");
        }

        // 4. Detect client-side amount or status tampering
        BigDecimal authoritativeAmount = MoneyUtils.scale(order.getTotalAmount());
        boolean tamperingDetected = false;
        String securityEventRef = null;

        Object clientAmountObj = req.getTamperedFields().getOrDefault("amount",
                req.getTamperedFields().getOrDefault("clientAmount", req.getTamperedFields().get("totalAmount")));
        if (clientAmountObj != null) {
            try {
                BigDecimal supplied = MoneyUtils.scale(new BigDecimal(clientAmountObj.toString()));
                if (supplied.compareTo(authoritativeAmount) != 0) {
                    tamperingDetected = true;
                    SecurityEvent ev = auditService.recordSecurityEvent(
                            principal.getId(), principal.getUserCode(), "PAYMENT_TAMPERING", "CRITICAL",
                            "/api/v1/payments/initiate", "POST", 201, ip, "BLOCKED",
                            "Amount manipulation detected on order " + order.getOrderReference() +
                                    ": client sent INR " + supplied + ", backend enforced authoritative INR " + authoritativeAmount
                    );
                    securityEventRef = ev.getEventReference();
                }
            } catch (NumberFormatException ignored) {
                tamperingDetected = true;
                SecurityEvent ev = auditService.recordSecurityEvent(
                        principal.getId(), principal.getUserCode(), "PAYMENT_TAMPERING", "HIGH",
                        "/api/v1/payments/initiate", "POST", 201, ip, "BLOCKED",
                        "Invalid client amount payload ignored on order " + order.getOrderReference()
                );
                securityEventRef = ev.getEventReference();
            }
        }

        Object clientStatus = req.getTamperedFields().get("status");
        if (clientStatus != null && "SUCCESS".equalsIgnoreCase(clientStatus.toString())) {
            tamperingDetected = true;
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "STATUS_MANIPULATION", "CRITICAL",
                    "/api/v1/payments/initiate", "POST", 201, ip, "BLOCKED",
                    "Client attempted to inject status=SUCCESS during payment initiation; ignored."
            );
            securityEventRef = ev.getEventReference();
        }

        // 5. Create payment gateway order exclusively with DB authoritative amount
        PaymentGatewayProvider.GatewayOrderResult gwOrder =
                gatewayProvider.createGatewayOrder(order.getOrderReference(), authoritativeAmount, order.getCurrency());

        Payment payment = new Payment();
        payment.setOrderId(order.getId());
        payment.setCustomerId(order.getCustomerId());
        payment.setProvider(gwOrder.provider());
        payment.setGatewayOrderId(gwOrder.gatewayOrderId());
        payment.setAuthoritativeAmount(authoritativeAmount);
        payment.setCurrency(order.getCurrency());
        payment.setStatus("PENDING");
        payment.setIdempotencyKey(idempotencyKey);
        Payment saved = paymentRepository.save(payment);

        order.setStatus("PAYMENT_PENDING");
        orderRepository.save(order);

        recordPaymentEvent(saved.getId(), "CREATED_AND_PENDING", "CREATED", "PENDING",
                "Gateway order " + saved.getGatewayOrderId() + " created for authoritative INR " + authoritativeAmount +
                        (tamperingDetected ? " (tampered client input ignored)" : ""));

        // Persist idempotency ledger
        IdempotencyRecord rec = new IdempotencyRecord();
        rec.setIdempotencyKey(idempotencyKey);
        rec.setUserId(principal.getId());
        rec.setEndpoint("/api/v1/payments/initiate");
        rec.setRequestHash(sha256(order.getOrderReference() + "|" + authoritativeAmount));
        rec.setResponseStatus(201);
        rec.setResponseBody("{\"paymentReference\":\"" + saved.getPaymentReference() + "\",\"amount\":" + authoritativeAmount + "}");
        rec.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        idempotencyRecordRepository.save(rec);

        meterRegistry.counter("securepay_payments_initiated_total", "provider", saved.getProvider()).increment();
        auditService.recordAudit(principal.getId(), principal.getUserCode(), "PAYMENT_INITIATED",
                "PAYMENT", saved.getPaymentReference(), ip,
                "{\"orderReference\":\"" + order.getOrderReference() + "\",\"authoritativeAmount\":" + authoritativeAmount + "}");

        String msg = tamperingDetected
                ? "Tampered client input detected and ignored. Gateway order created using authoritative backend amount INR " + authoritativeAmount
                : "Payment order created with authoritative backend amount INR " + authoritativeAmount;
        return new PaymentDtos.InitiatePaymentResponse(saved, false, tamperingDetected, securityEventRef, msg);
    }

    @Transactional(readOnly = true)
    public PaymentGatewayProvider.MockGatewayApproval authorizeAtMockProvider(AuthenticatedUser principal,
                                                                              String paymentReference,
                                                                              String ip) {
        Payment payment = loadOwnedPayment(principal, paymentReference, "/api/v1/payments/" + paymentReference + "/mock-authorize", "POST", ip);
        if (!"MOCK".equalsIgnoreCase(payment.getProvider())) {
            throw new AppExceptions.BadRequestException("Mock provider authorization is only available for MOCK payments.");
        }
        return gatewayProvider.simulateMockProviderAuthorization(payment.getGatewayOrderId(), payment.getAuthoritativeAmount());
    }

    @Transactional(noRollbackFor = AppExceptions.PaymentVerificationException.class)
    public Payment verifyPayment(AuthenticatedUser principal, PaymentDtos.VerifyPaymentRequest req, String ip) {
        Payment payment = loadOwnedPayment(principal, req.getPaymentReference(), "/api/v1/payments/verify", "POST", ip);

        if ("SUCCESS".equals(payment.getStatus())) {
            return payment;
        }

        // Explicitly detect client-supplied status="SUCCESS" bypass attempts
        Object clientStatus = req.getTamperedFields().get("status");
        boolean signaturePresent = req.getGatewaySignature() != null && !req.getGatewaySignature().isBlank();
        if (clientStatus != null && "SUCCESS".equalsIgnoreCase(clientStatus.toString()) && !signaturePresent) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "STATUS_MANIPULATION", "CRITICAL",
                    "/api/v1/payments/verify", "POST", 422, ip, "BLOCKED",
                    "Client attempted to force payment " + payment.getPaymentReference() + " to SUCCESS without provider signature."
            );
            recordPaymentEvent(payment.getId(), "TAMPER_DETECTED", payment.getStatus(), payment.getStatus(),
                    "Rejected unsigned client status=SUCCESS attempt");
            meterRegistry.counter("securepay_payments_completed_total", "status", "FAILED").increment();
            throw new AppExceptions.PaymentVerificationException(
                    "Client-supplied payment status is never trusted. Valid cryptographic gateway signature is required.",
                    ev.getEventReference()
            );
        }

        if (req.getGatewayOrderId() == null || !payment.getGatewayOrderId().equals(req.getGatewayOrderId())) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "PAYMENT_TAMPERING", "CRITICAL",
                    "/api/v1/payments/verify", "POST", 422, ip, "BLOCKED",
                    "Gateway order ID mismatch during verification for " + payment.getPaymentReference()
            );
            throw new AppExceptions.PaymentVerificationException("Gateway order ID mismatch.", ev.getEventReference());
        }

        // Check if client tried to submit a tampered amount in verification body
        Object tamperedAmt = req.getTamperedFields().get("amount");
        if (tamperedAmt != null) {
            try {
                BigDecimal supplied = MoneyUtils.scale(new BigDecimal(tamperedAmt.toString()));
                if (supplied.compareTo(payment.getAuthoritativeAmount()) != 0) {
                    SecurityEvent ev = auditService.recordSecurityEvent(
                            principal.getId(), principal.getUserCode(), "PAYMENT_TAMPERING", "CRITICAL",
                            "/api/v1/payments/verify", "POST", 422, ip, "BLOCKED",
                            "Verification amount mismatch: supplied INR " + supplied + " vs authoritative INR " + payment.getAuthoritativeAmount()
                    );
                    throw new AppExceptions.PaymentVerificationException(
                            "Payment amount does not match authoritative order amount.", ev.getEventReference());
                }
            } catch (NumberFormatException ignored) {
                // fall through to cryptographic check
            }
        }

        boolean validSignature = gatewayProvider.verifyPaymentSignature(
                payment.getProvider(), payment.getGatewayOrderId(), req.getGatewayPaymentId(),
                payment.getAuthoritativeAmount(), req.getGatewaySignature()
        );

        if (!validSignature) {
            payment.setStatus("FAILED");
            payment.setFailureReason("Gateway cryptographic signature verification failed");
            paymentRepository.save(payment);

            Order order = orderRepository.findById(payment.getOrderId()).orElse(null);
            if (order != null) {
                order.setStatus("FAILED");
                orderRepository.save(order);
            }

            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "STATUS_MANIPULATION", "CRITICAL",
                    "/api/v1/payments/verify", "POST", 422, ip, "BLOCKED",
                    "Invalid gateway HMAC signature rejected for payment " + payment.getPaymentReference()
            );
            recordPaymentEvent(payment.getId(), "VERIFICATION_FAILED", "PENDING", "FAILED",
                    "Invalid HMAC-SHA256 gateway signature");
            meterRegistry.counter("securepay_payments_completed_total", "status", "FAILED").increment();
            throw new AppExceptions.PaymentVerificationException(
                    "Payment signature verification failed. Payment marked FAILED.", ev.getEventReference());
        }

        payment.setGatewayPaymentId(req.getGatewayPaymentId());
        payment.setStatus("SUCCESS");
        payment.setFailureReason(null);
        Payment saved = paymentRepository.save(payment);

        Order order = orderRepository.findById(payment.getOrderId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Order missing for payment."));
        order.setStatus("PAID");
        orderRepository.save(order);

        recordPaymentEvent(saved.getId(), "VERIFIED", "PENDING", "SUCCESS",
                "Cryptographically verified payment " + saved.getGatewayPaymentId() + " for INR " + saved.getAuthoritativeAmount());
        meterRegistry.counter("securepay_payments_completed_total", "status", "SUCCESS").increment();
        auditService.recordAudit(principal.getId(), principal.getUserCode(), "PAYMENT_VERIFIED",
                "PAYMENT", saved.getPaymentReference(), ip,
                "{\"gatewayPaymentId\":\"" + saved.getGatewayPaymentId() + "\",\"amount\":" + saved.getAuthoritativeAmount() + "}");

        return saved;
    }

    @Transactional
    public Payment handleWebhook(String provider, String rawPayload, String signatureHeader, String ip) {
        if (!gatewayProvider.verifyWebhookSignature(provider, rawPayload, signatureHeader)) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    null, "WEBHOOK", "WEBHOOK_SIGNATURE_INVALID", "CRITICAL",
                    "/api/v1/payments/webhook/" + provider, "POST", 401, ip, "BLOCKED",
                    "Rejected unauthenticated payment webhook with invalid HMAC signature."
            );
            throw new AppExceptions.UnauthorizedException("Invalid webhook signature.", ev.getEventReference());
        }

        try {
            JsonNode node = objectMapper.readTree(rawPayload);
            String gatewayOrderId = node.path("gatewayOrderId").asText("");
            String gatewayPaymentId = node.path("gatewayPaymentId").asText("");
            String event = node.path("event").asText("payment.captured");

            Payment payment = paymentRepository.findByGatewayOrderId(gatewayOrderId)
                    .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Payment not found for gatewayOrderId: " + gatewayOrderId));

            // Idempotent webhook processing
            if ("SUCCESS".equals(payment.getStatus())) {
                return payment;
            }

            if ("payment.captured".equalsIgnoreCase(event)) {
                payment.setGatewayPaymentId(gatewayPaymentId.isBlank() ? "wh_" + payment.getGatewayOrderId() : gatewayPaymentId);
                payment.setStatus("SUCCESS");
                payment.setReconciled(true);
                payment.setReconciledAt(Instant.now());
                paymentRepository.save(payment);

                orderRepository.findById(payment.getOrderId()).ifPresent(o -> {
                    o.setStatus("PAID");
                    orderRepository.save(o);
                });
                recordPaymentEvent(payment.getId(), "WEBHOOK_CAPTURED", "PENDING", "SUCCESS", "Verified webhook payment.captured");
            } else if ("payment.failed".equalsIgnoreCase(event)) {
                payment.setStatus("FAILED");
                payment.setFailureReason(node.path("reason").asText("Gateway reported failure"));
                paymentRepository.save(payment);
                recordPaymentEvent(payment.getId(), "WEBHOOK_FAILED", "PENDING", "FAILED", "Verified webhook payment.failed");
            }
            return payment;
        } catch (AppExceptions.ResourceNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AppExceptions.BadRequestException("Invalid webhook JSON payload.");
        }
    }

    @Transactional(readOnly = true)
    public Page<Payment> listPayments(AuthenticatedUser principal, Pageable pageable) {
        if (principal.isAdmin()) {
            return paymentRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return paymentRepository.findByCustomerIdOrderByCreatedAtDesc(principal.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public PaymentDtos.PaymentDetailResponse getPaymentDetail(AuthenticatedUser principal, String paymentReference, String ip) {
        Payment p = loadOwnedPayment(principal, paymentReference, "/api/v1/payments/" + paymentReference, "GET", ip);
        List<PaymentEvent> events = paymentEventRepository.findByPaymentIdOrderByCreatedAtAsc(p.getId());
        List<Refund> refunds = refundRepository.findByPaymentIdOrderByCreatedAtDesc(p.getId());
        return new PaymentDtos.PaymentDetailResponse(p, events, refunds);
    }

    @Transactional(readOnly = true)
    public PaymentDtos.PaymentReceiptResponse getReceipt(AuthenticatedUser principal, String paymentReference, String ip) {
        Payment p = loadOwnedPayment(principal, paymentReference, "/api/v1/payments/" + paymentReference + "/receipt", "GET", ip);
        if (!"SUCCESS".equals(p.getStatus())) {
            throw new AppExceptions.BadRequestException("Receipts are only available for verified SUCCESS payments.");
        }
        Order o = orderRepository.findById(p.getOrderId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Associated order not found."));
        return new PaymentDtos.PaymentReceiptResponse(
                "RCPT-" + p.getPaymentReference(),
                p.getPaymentReference(),
                o.getOrderReference(),
                o.getCustomerCode(),
                o.getSubtotalAmount(),
                o.getGstAmount(),
                o.getTotalAmount(),
                p.getCurrency(),
                p.getProvider(),
                p.getGatewayPaymentId(),
                p.getStatus(),
                p.getUpdatedAt()
        );
    }

    @Transactional
    public Payment reconcilePayment(AuthenticatedUser admin, String paymentReference, String ip) {
        Payment p = paymentRepository.findByPaymentReference(paymentReference)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Payment not found."));
        p.setReconciled(true);
        p.setReconciledAt(Instant.now());
        Payment saved = paymentRepository.save(p);
        recordPaymentEvent(saved.getId(), "RECONCILED", saved.getStatus(), saved.getStatus(),
                "Reconciled by admin " + admin.getUserCode());
        auditService.recordAudit(admin.getId(), admin.getUserCode(), "PAYMENT_RECONCILED",
                "PAYMENT", saved.getPaymentReference(), ip, "{}");
        return saved;
    }

    @Transactional
    public Refund initiateRefund(AuthenticatedUser admin, String paymentReference, PaymentDtos.RefundRequest req, String ip) {
        Payment p = paymentRepository.findByPaymentReference(paymentReference)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Payment not found."));
        if (!"SUCCESS".equals(p.getStatus())) {
            throw new AppExceptions.BadRequestException("Only SUCCESS payments can be refunded.");
        }
        BigDecimal refundAmount = req.amount() != null ? MoneyUtils.scale(req.amount()) : p.getAuthoritativeAmount();
        if (refundAmount.compareTo(p.getAuthoritativeAmount()) > 0) {
            throw new AppExceptions.BadRequestException("Refund amount cannot exceed authoritative payment amount.");
        }

        String gwRefundId = gatewayProvider.createGatewayRefund(p.getProvider(), p.getGatewayPaymentId(), refundAmount);

        Refund refund = new Refund();
        refund.setPaymentId(p.getId());
        refund.setRefundAmount(refundAmount);
        refund.setReason(req.reason().trim());
        refund.setStatus("PROCESSED");
        refund.setGatewayRefundId(gwRefundId);
        refund.setInitiatedBy(admin.getId());
        Refund saved = refundRepository.save(refund);

        if (refundAmount.compareTo(p.getAuthoritativeAmount()) == 0) {
            orderRepository.findById(p.getOrderId()).ifPresent(o -> {
                o.setStatus("REFUNDED");
                orderRepository.save(o);
            });
        }

        recordPaymentEvent(p.getId(), "REFUND_PROCESSED", p.getStatus(), p.getStatus(),
                "Refund " + saved.getRefundReference() + " processed for INR " + refundAmount);
        auditService.recordAudit(admin.getId(), admin.getUserCode(), "REFUND_PROCESSED",
                "REFUND", saved.getRefundReference(), ip,
                "{\"paymentReference\":\"" + p.getPaymentReference() + "\",\"amount\":" + refundAmount + "}");
        return saved;
    }

    private Payment loadOwnedPayment(AuthenticatedUser principal, String ref, String endpoint, String method, String ip) {
        Payment p = paymentRepository.findByPaymentReference(ref)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Payment not found: " + ref));
        if (!principal.isAdmin() && !p.getCustomerId().equals(principal.getId())) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "IDOR_ATTEMPT", "HIGH",
                    endpoint, method, 403, ip, "BLOCKED",
                    "Customer " + principal.getUserCode() + " attempted unauthorized access to payment " + ref
            );
            throw new AppExceptions.ForbiddenAccessException("Access denied: you do not own this payment.", ev.getEventReference());
        }
        return p;
    }

    private void recordPaymentEvent(java.util.UUID paymentId, String type, String prev, String next, String details) {
        PaymentEvent pe = new PaymentEvent();
        pe.setPaymentId(paymentId);
        pe.setEventType(type);
        pe.setPreviousStatus(prev);
        pe.setNewStatus(next);
        pe.setDetails(details);
        pe.setCorrelationId(MDC.get("correlationId"));
        paymentEventRepository.save(pe);
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
