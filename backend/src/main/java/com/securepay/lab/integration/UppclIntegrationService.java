package com.securepay.lab.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.lab.audit.AuditService;
import com.securepay.lab.audit.SecurityEvent;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.common.MoneyUtils;
import com.securepay.lab.order.Order;
import com.securepay.lab.order.OrderItem;
import com.securepay.lab.order.OrderRepository;
import com.securepay.lab.payment.*;
import com.securepay.lab.tax.TaxEngineService;
import com.securepay.lab.user.User;
import com.securepay.lab.user.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class UppclIntegrationService {
    private static final Logger log = LoggerFactory.getLogger(UppclIntegrationService.class);
    private static final UUID UPPCL_PRODUCT_ID = UUID.fromString("22222222-2222-2222-2222-222222222299");
    private static final long MAX_TIMESTAMP_SKEW_SECONDS = 300L;

    private final ElectricityConsumerRepository consumerRepo;
    private final IntegrationClientRepository clientRepo;
    private final WebhookDeliveryRepository deliveryRepo;
    private final OrderRepository orderRepo;
    private final PaymentRepository paymentRepo;
    private final PaymentEventRepository paymentEventRepo;
    private final IdempotencyRecordRepository idempotencyRepo;
    private final UserRepository userRepo;
    private final PaymentGatewayProvider gatewayProvider;
    private final TaxEngineService taxEngineService;
    private final AuditService auditService;
    private final MeterRegistry meterRegistry;
    private final ObjectMapper objectMapper;
    private final SecureRandom secureRandom = new SecureRandom();
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    public UppclIntegrationService(ElectricityConsumerRepository consumerRepo,
                                   IntegrationClientRepository clientRepo,
                                   WebhookDeliveryRepository deliveryRepo,
                                   OrderRepository orderRepo,
                                   PaymentRepository paymentRepo,
                                   PaymentEventRepository paymentEventRepo,
                                   IdempotencyRecordRepository idempotencyRepo,
                                   UserRepository userRepo,
                                   PaymentGatewayProvider gatewayProvider,
                                   TaxEngineService taxEngineService,
                                   AuditService auditService,
                                   MeterRegistry meterRegistry,
                                   ObjectMapper objectMapper) {
        this.consumerRepo = consumerRepo;
        this.clientRepo = clientRepo;
        this.deliveryRepo = deliveryRepo;
        this.orderRepo = orderRepo;
        this.paymentRepo = paymentRepo;
        this.paymentEventRepo = paymentEventRepo;
        this.idempotencyRepo = idempotencyRepo;
        this.userRepo = userRepo;
        this.gatewayProvider = gatewayProvider;
        this.taxEngineService = taxEngineService;
        this.auditService = auditService;
        this.meterRegistry = meterRegistry;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Page<ElectricityConsumer> listConsumers(String discom, String division, String meterType, String search, Pageable pageable) {
        Specification<ElectricityConsumer> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (discom != null && !discom.isBlank()) {
                ps.add(cb.equal(cb.upper(root.get("discomCode")), discom.trim().toUpperCase()));
            }
            if (division != null && !division.isBlank()) {
                ps.add(cb.equal(root.get("divisionName"), division.trim()));
            }
            if (meterType != null && !meterType.isBlank()) {
                ps.add(cb.equal(cb.upper(root.get("meterType")), meterType.trim().toUpperCase()));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                ps.add(cb.or(
                        cb.like(cb.lower(root.get("accountNumber")), pattern),
                        cb.like(cb.lower(root.get("consumerName")), pattern),
                        cb.like(cb.lower(root.get("divisionName")), pattern),
                        cb.like(cb.lower(root.get("meterNumber")), pattern)
                ));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by("discomCode").ascending().and(Sort.by("accountNumber").ascending()));
        return consumerRepo.findAll(spec, sorted);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDiscomSummary() {
        List<Map<String, Object>> discoms = new ArrayList<>();
        for (String code : List.of("DVVNL", "MVVNL", "PVVNL", "PUVVNL", "KESCO")) {
            long total = consumerRepo.countByDiscomCode(code);
            long postpaid = consumerRepo.countByDiscomCodeAndMeterType(code, "POSTPAID");
            long prepaid = consumerRepo.countByDiscomCodeAndMeterType(code, "PREPAID");
            discoms.add(Map.of("discomCode", code, "total", total, "postpaid", postpaid, "prepaid", prepaid));
        }
        return Map.of("totalConsumers", consumerRepo.count(), "discoms", discoms);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getConsumerBillDetail(String accountNumber) {
        ElectricityConsumer c = consumerRepo.findByAccountNumber(accountNumber.trim())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("UPPCL consumer not found: " + accountNumber));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("consumer", c);
        if ("POSTPAID".equals(c.getMeterType())) {
            BigDecimal principal = MoneyUtils.scale(
                    (c.getBillAmount() != null ? c.getBillAmount() : BigDecimal.ZERO)
                            .add(c.getLatePaymentSurcharge() != null ? c.getLatePaymentSurcharge() : BigDecimal.ZERO));
            out.put("taxCalculation", taxEngineService.calculateTaxes(principal, "POSTPAID_BILL"));
        } else {
            out.put("sampleTaxCalculation500", taxEngineService.calculateTaxes(new BigDecimal("500.00"), "PREPAID_RECHARGE"));
        }
        return out;
    }

    /**
     * Signed Inbound Webhook allowing external apps (Angular BFF, PHP, Mobile Backend)
     * to create an authoritative Order + Payment for any UPPCL consumer.
     */
    @Transactional(noRollbackFor = {AppExceptions.UnauthorizedException.class, AppExceptions.BadRequestException.class})
    public Map<String, Object> createOrderAndPaymentViaWebhook(String clientId,
                                                               String timestampHeader,
                                                               String signatureHeader,
                                                               String idempotencyKey,
                                                               String rawBody,
                                                               String ip) {
        long startNs = System.nanoTime();
        IntegrationClient client = verifyInboundSignature(
                clientId, timestampHeader, signatureHeader, rawBody, "/api/v1/integrations/webhooks/create-order-payment", ip);

        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new AppExceptions.BadRequestException("Idempotency-Key header is required on webhook requests.");
        }

        // Idempotent Replay Detection
        Optional<Payment> existingPay = paymentRepo.findByIdempotencyKey(idempotencyKey);
        if (existingPay.isPresent()) {
            Payment p = existingPay.get();
            Order o = orderRepo.findById(p.getOrderId()).orElseThrow();
            SecurityEvent ev = auditService.recordSecurityEvent(
                    null, client.getClientId(), "REPLAY_DETECTED", "MEDIUM",
                    "/api/v1/integrations/webhooks/create-order-payment", "POST", 200, ip, "BLOCKED",
                    "Duplicate external webhook replay blocked via Idempotency-Key=" + idempotencyKey
            );
            Map<String, Object> replayRes = buildWebhookOrderResponse(o, p, null, true, false, ev.getEventReference(),
                    "Idempotent replay detected: returning existing Order and Payment without duplicate creation.");
            recordDelivery("INBOUND", client.getClientId(), "order_payment.create.replay",
                    "/api/v1/integrations/webhooks/create-order-payment", o.getOrderReference(), p.getPaymentReference(),
                    200, true, rawBody, toJson(replayRes), elapsedMs(startNs));
            return replayRes;
        }

        JsonNode json = parseJson(rawBody);
        String accountNumber = json.path("accountNumber").asText("").trim();
        if (accountNumber.isBlank()) {
            throw new AppExceptions.BadRequestException("accountNumber is required.");
        }

        ElectricityConsumer consumer = consumerRepo.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("UPPCL consumer not found: " + accountNumber));

        boolean isPostpaid = "POSTPAID".equalsIgnoreCase(consumer.getMeterType());
        if (isPostpaid && "PAID".equalsIgnoreCase(consumer.getBillStatus())) {
            throw new AppExceptions.ConflictException("Postpaid bill " + consumer.getBillNumber() + " is already PAID.");
        }

        boolean tamperingDetected = false;
        String securityEventRef = null;
        BigDecimal principalAmount;
        String taxScope = isPostpaid ? "POSTPAID_BILL" : "PREPAID_RECHARGE";

        if (isPostpaid) {
            // Authoritative bill principal from PostgreSQL (bill_amount + late_payment_surcharge)
            principalAmount = MoneyUtils.scale(
                    consumer.getBillAmount().add(consumer.getLatePaymentSurcharge()));
            TaxEngineService.TaxCalculationResult taxCalc = taxEngineService.calculateTaxes(principalAmount, taxScope);

            // Detect client-side amount tampering on postpaid bill
            BigDecimal suppliedAmount = extractOptionalAmount(json);
            if (suppliedAmount != null && suppliedAmount.compareTo(taxCalc.grandTotal()) != 0
                    && suppliedAmount.compareTo(principalAmount) != 0) {
                tamperingDetected = true;
                SecurityEvent ev = auditService.recordSecurityEvent(
                        null, client.getClientId(), "PAYMENT_TAMPERING", "CRITICAL",
                        "/api/v1/integrations/webhooks/create-order-payment", "POST", 201, ip, "BLOCKED",
                        "External client " + client.getClientId() + " supplied tampered postpaid amount INR " + suppliedAmount +
                                " for UPPCL A/C " + accountNumber + " (" + consumer.getDiscomCode() + "). Backend enforced authoritative INR " + taxCalc.grandTotal()
                );
                securityEventRef = ev.getEventReference();
            }
            return persistExternalOrderAndPayment(client, consumer, taxCalc, idempotencyKey, rawBody,
                    tamperingDetected, securityEventRef, ip, startNs);
        } else {
            // Prepaid Smart Meter Recharge: validate bounds strictly on server
            BigDecimal rechargeAmt = extractOptionalAmount(json);
            if (rechargeAmt == null) {
                rechargeAmt = new BigDecimal("500.00");
            }
            if (rechargeAmt.compareTo(consumer.getMinRechargeAmount()) < 0
                    || rechargeAmt.compareTo(consumer.getMaxRechargeAmount()) > 0) {
                SecurityEvent ev = auditService.recordSecurityEvent(
                        null, client.getClientId(), "PAYMENT_TAMPERING", "HIGH",
                        "/api/v1/integrations/webhooks/create-order-payment", "POST", 400, ip, "BLOCKED",
                        "Rejected invalid prepaid recharge INR " + rechargeAmt + " for UPPCL A/C " + accountNumber +
                                " (allowed range: INR " + consumer.getMinRechargeAmount() + " - " + consumer.getMaxRechargeAmount() + ")"
                );
                recordDelivery("INBOUND", client.getClientId(), "order_payment.create.rejected",
                        "/api/v1/integrations/webhooks/create-order-payment", null, null,
                        400, true, rawBody, "{\"error\":\"Invalid prepaid recharge amount\"}", elapsedMs(startNs));
                throw new AppExceptions.BadRequestException(
                        "Prepaid recharge amount must be between INR " + consumer.getMinRechargeAmount() +
                                " and INR " + consumer.getMaxRechargeAmount() + ".", ev.getEventReference());
            }
            TaxEngineService.TaxCalculationResult taxCalc = taxEngineService.calculateTaxes(rechargeAmt, taxScope);
            return persistExternalOrderAndPayment(client, consumer, taxCalc, idempotencyKey, rawBody,
                    false, null, ip, startNs);
        }
    }

    /**
     * Completes mock payment verification for an externally created payment, updates UPPCL consumer
     * bill/prepaid balance + STS token, and dispatches an outbound HMAC-signed webhook callback.
     */
    @Transactional(noRollbackFor = {AppExceptions.UnauthorizedException.class, AppExceptions.PaymentVerificationException.class})
    public Map<String, Object> completeMockPaymentViaWebhook(String clientId,
                                                             String timestampHeader,
                                                             String signatureHeader,
                                                             String rawBody,
                                                             String ip) {
        long startNs = System.nanoTime();
        IntegrationClient client = verifyInboundSignature(
                clientId, timestampHeader, signatureHeader, rawBody, "/api/v1/integrations/webhooks/complete-mock-payment", ip);

        JsonNode json = parseJson(rawBody);
        String paymentRef = json.path("paymentReference").asText("").trim();
        if (paymentRef.isBlank()) {
            throw new AppExceptions.BadRequestException("paymentReference is required.");
        }

        // Reject attempts to spoof status=SUCCESS without provider authorization flag
        if ("SPOOF_UNSIGNED".equalsIgnoreCase(json.path("mode").asText(""))) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    null, client.getClientId(), "STATUS_MANIPULATION", "CRITICAL",
                    "/api/v1/integrations/webhooks/complete-mock-payment", "POST", 422, ip, "BLOCKED",
                    "External client attempted unsigned status=SUCCESS spoof for " + paymentRef
            );
            throw new AppExceptions.PaymentVerificationException(
                    "Untrusted client status=SUCCESS rejected. Cryptographic gateway verification is required.", ev.getEventReference());
        }

        Payment payment = paymentRepo.findByPaymentReference(paymentRef)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Payment not found: " + paymentRef));
        Order order = orderRepo.findById(payment.getOrderId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Order missing for payment: " + paymentRef));

        ElectricityConsumer consumer = order.getConsumerAccountNumber() != null
                ? consumerRepo.findByAccountNumber(order.getConsumerAccountNumber()).orElse(null)
                : null;

        String stsToken = null;
        if (!"SUCCESS".equals(payment.getStatus())) {
            // Perform authoritative provider HMAC signing & verification
            var approval = gatewayProvider.simulateMockProviderAuthorization(payment.getGatewayOrderId(), payment.getAuthoritativeAmount());
            boolean verified = gatewayProvider.verifyPaymentSignature(
                    payment.getProvider(), payment.getGatewayOrderId(), approval.gatewayPaymentId(),
                    payment.getAuthoritativeAmount(), approval.signature());
            if (!verified) {
                throw new AppExceptions.PaymentVerificationException("Gateway HMAC verification failed.", null);
            }

            payment.setGatewayPaymentId(approval.gatewayPaymentId());
            payment.setStatus("SUCCESS");
            payment.setReconciled(true);
            payment.setReconciledAt(Instant.now());
            paymentRepo.save(payment);

            order.setStatus("PAID");
            orderRepo.save(order);

            PaymentEvent pe = new PaymentEvent();
            pe.setPaymentId(payment.getId());
            pe.setEventType("EXTERNAL_VERIFIED");
            pe.setPreviousStatus("PENDING");
            pe.setNewStatus("SUCCESS");
            pe.setDetails("Verified by Mock Gateway for external client " + client.getClientId());
            pe.setCorrelationId(MDC.get("correlationId"));
            paymentEventRepo.save(pe);

            if (consumer != null) {
                if ("POSTPAID".equalsIgnoreCase(consumer.getMeterType())) {
                    consumer.setBillStatus("PAID");
                } else {
                    BigDecimal current = consumer.getCurrentBalance() != null ? consumer.getCurrentBalance() : BigDecimal.ZERO;
                    consumer.setCurrentBalance(MoneyUtils.scale(current.add(order.getSubtotalAmount())));
                    stsToken = generateStsToken();
                    consumer.setLastStsToken(stsToken);
                }
                consumerRepo.save(consumer);
            }
            meterRegistry.counter("securepay_payments_completed_total", "status", "SUCCESS").increment();
        } else if (consumer != null) {
            stsToken = consumer.getLastStsToken();
        }

        // Dispatch signed outbound callback webhook back to partner (e.g., PHP webhook-receiver.php or Angular BFF)
        Map<String, Object> callbackPayload = new LinkedHashMap<>();
        callbackPayload.put("event", "payment.succeeded");
        callbackPayload.put("timestampUtc", Instant.now().toString());
        callbackPayload.put("clientId", client.getClientId());
        callbackPayload.put("orderReference", order.getOrderReference());
        callbackPayload.put("paymentReference", payment.getPaymentReference());
        callbackPayload.put("gatewayPaymentId", payment.getGatewayPaymentId());
        callbackPayload.put("authoritativeAmount", payment.getAuthoritativeAmount());
        callbackPayload.put("principalAmount", order.getSubtotalAmount());
        callbackPayload.put("totalTaxAmount", order.getGstAmount());
        callbackPayload.put("currency", payment.getCurrency());
        callbackPayload.put("status", payment.getStatus());
        if (consumer != null) {
            callbackPayload.put("accountNumber", consumer.getAccountNumber());
            callbackPayload.put("consumerName", consumer.getConsumerName());
            callbackPayload.put("discomCode", consumer.getDiscomCode());
            callbackPayload.put("divisionName", consumer.getDivisionName());
            callbackPayload.put("meterType", consumer.getMeterType());
            callbackPayload.put("updatedBillStatus", consumer.getBillStatus());
            callbackPayload.put("updatedBalance", consumer.getCurrentBalance());
            if (stsToken != null) callbackPayload.put("stsToken", stsToken);
        }

        WebhookDelivery outboundDelivery = dispatchOutboundWebhook(client, order.getOrderReference(), payment.getPaymentReference(), callbackPayload);

        Map<String, Object> response = new LinkedHashMap<>(callbackPayload);
        response.put("outboundWebhookDelivery", outboundDelivery != null ? Map.of(
                "deliveryReference", outboundDelivery.getDeliveryReference(),
                "targetUrl", outboundDelivery.getTargetUrl(),
                "httpStatus", outboundDelivery.getHttpStatus(),
                "latencyMs", outboundDelivery.getLatencyMs()
        ) : Map.of("status", "NO_CALLBACK_URL_CONFIGURED"));

        recordDelivery("INBOUND", client.getClientId(), "payment.complete",
                "/api/v1/integrations/webhooks/complete-mock-payment", order.getOrderReference(), payment.getPaymentReference(),
                200, true, rawBody, toJson(response), elapsedMs(startNs));
        return response;
    }

    private Map<String, Object> persistExternalOrderAndPayment(IntegrationClient client,
                                                               ElectricityConsumer consumer,
                                                               TaxEngineService.TaxCalculationResult taxCalc,
                                                               String idempotencyKey,
                                                               String rawBody,
                                                               boolean tamperingDetected,
                                                               String securityEventRef,
                                                               String ip,
                                                               long startNs) {
        User systemOwner = userRepo.findByEmailIgnoreCase("customer@securepay.demo")
                .orElseGet(() -> userRepo.findAll().stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No seed user available")));

        Order order = new Order();
        order.setCustomerId(systemOwner.getId());
        order.setCustomerCode("UPPCL-" + consumer.getAccountNumber());
        order.setSubtotalAmount(taxCalc.principalAmount());
        order.setGstAmount(taxCalc.totalTaxAmount());
        order.setTotalAmount(taxCalc.grandTotal());
        order.setCurrency("INR");
        order.setStatus("PAYMENT_PENDING");
        order.setExternalClientId(client.getClientId());
        order.setConsumerAccountNumber(consumer.getAccountNumber());
        order.setDiscomCode(consumer.getDiscomCode());
        order.setMeterType(consumer.getMeterType());
        order.setTaxBreakdownJson(toJson(taxCalc.taxLines()));

        OrderItem item = new OrderItem();
        item.setProductId(UPPCL_PRODUCT_ID);
        item.setProductCodeSnapshot("UPPCL-" + consumer.getDiscomCode() + "-" + consumer.getMeterType());
        item.setProductNameSnapshot(consumer.getDiscomCode() + " " + consumer.getMeterType() +
                " (" + consumer.getAccountNumber() + " - " + consumer.getDivisionName() + ")");
        item.setUnitPriceSnapshot(taxCalc.principalAmount());
        item.setGstPercentageSnapshot(BigDecimal.ZERO.setScale(2));
        item.setQuantity(1);
        item.setLineSubtotal(taxCalc.principalAmount());
        item.setLineGstAmount(taxCalc.totalTaxAmount());
        item.setLineTotal(taxCalc.grandTotal());
        order.addItem(item);

        Order savedOrder = orderRepo.save(order);

        PaymentGatewayProvider.GatewayOrderResult gwOrder =
                gatewayProvider.createGatewayOrder(savedOrder.getOrderReference(), taxCalc.grandTotal(), "INR");

        Payment payment = new Payment();
        payment.setOrderId(savedOrder.getId());
        payment.setCustomerId(systemOwner.getId());
        payment.setProvider(gwOrder.provider());
        payment.setGatewayOrderId(gwOrder.gatewayOrderId());
        payment.setAuthoritativeAmount(taxCalc.grandTotal());
        payment.setCurrency("INR");
        payment.setStatus("PENDING");
        payment.setIdempotencyKey(idempotencyKey);
        Payment savedPayment = paymentRepo.save(payment);

        PaymentEvent pe = new PaymentEvent();
        pe.setPaymentId(savedPayment.getId());
        pe.setEventType("EXTERNAL_WEBHOOK_INITIATED");
        pe.setPreviousStatus("CREATED");
        pe.setNewStatus("PENDING");
        pe.setDetails("Created via signed webhook from " + client.getClientId() + " for UPPCL A/C " + consumer.getAccountNumber());
        pe.setCorrelationId(MDC.get("correlationId"));
        paymentEventRepo.save(pe);

        IdempotencyRecord idem = new IdempotencyRecord();
        idem.setIdempotencyKey(idempotencyKey);
        idem.setUserId(systemOwner.getId());
        idem.setEndpoint("/api/v1/integrations/webhooks/create-order-payment");
        idem.setRequestHash(sha256(client.getClientId() + "|" + consumer.getAccountNumber() + "|" + taxCalc.grandTotal()));
        idem.setResponseStatus(201);
        idem.setResponseBody("{\"orderReference\":\"" + savedOrder.getOrderReference() + "\",\"paymentReference\":\"" + savedPayment.getPaymentReference() + "\"}");
        idem.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        idempotencyRepo.save(idem);

        meterRegistry.counter("securepay_payments_initiated_total", "provider", savedPayment.getProvider()).increment();
        auditService.recordAudit(null, client.getClientId(), "EXTERNAL_ORDER_PAYMENT_CREATED",
                "PAYMENT", savedPayment.getPaymentReference(), ip,
                "{\"accountNumber\":\"" + consumer.getAccountNumber() + "\",\"discom\":\"" + consumer.getDiscomCode() +
                        "\",\"total\":" + taxCalc.grandTotal() + "}");

        String msg = tamperingDetected
                ? "Tampered client amount detected and ignored! Authoritative UPPCL bill amount INR " + taxCalc.grandTotal() + " enforced."
                : "Order & Payment created with authoritative backend total INR " + taxCalc.grandTotal();

        Map<String, Object> out = buildWebhookOrderResponse(savedOrder, savedPayment, taxCalc, false, tamperingDetected, securityEventRef, msg);
        recordDelivery("INBOUND", client.getClientId(), "order_payment.created",
                "/api/v1/integrations/webhooks/create-order-payment", savedOrder.getOrderReference(), savedPayment.getPaymentReference(),
                201, true, rawBody, toJson(out), elapsedMs(startNs));
        return out;
    }

    private WebhookDelivery dispatchOutboundWebhook(IntegrationClient client, String orderRef, String paymentRef, Map<String, Object> payload) {
        if (client.getCallbackUrl() == null || client.getCallbackUrl().isBlank()) {
            return null;
        }
        String body = toJson(payload);
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String sig = computeHmac(ts + "." + body, client.getWebhookSecret());
        String deliveryId = "DLV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        long startNs = System.nanoTime();

        int status = 0;
        String respText;
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(client.getCallbackUrl()))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .header("X-SecurePay-Event", "payment.succeeded")
                    .header("X-SecurePay-Timestamp", ts)
                    .header("X-SecurePay-Signature", sig)
                    .header("X-Delivery-Id", deliveryId)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            status = resp.statusCode();
            respText = resp.body() != null && resp.body().length() > 1000 ? resp.body().substring(0, 1000) : resp.body();
        } catch (Exception ex) {
            status = 502;
            respText = "Outbound callback unreachable: " + ex.getMessage();
            log.warn("Outbound webhook delivery failed to {}: {}", client.getCallbackUrl(), ex.getMessage());
        }

        return recordDelivery("OUTBOUND", client.getClientId(), "payment.succeeded",
                client.getCallbackUrl(), orderRef, paymentRef, status, status >= 200 && status < 300,
                body, respText, elapsedMs(startNs));
    }

    private IntegrationClient verifyInboundSignature(String clientId, String tsHeader, String sigHeader,
                                                     String rawBody, String endpoint, String ip) {
        if (clientId == null || clientId.isBlank()) {
            throw new AppExceptions.UnauthorizedException("X-Client-Id header is required.");
        }
        IntegrationClient client = clientRepo.findByClientId(clientId.trim())
                .filter(IntegrationClient::isActive)
                .orElseThrow(() -> {
                    SecurityEvent ev = auditService.recordSecurityEvent(
                            null, clientId, "WEBHOOK_SIGNATURE_INVALID", "HIGH", endpoint, "POST", 401, ip, "BLOCKED",
                            "Unknown or inactive external webhook clientId: " + clientId);
                    return new AppExceptions.UnauthorizedException("Unknown or inactive webhook client.", ev.getEventReference());
                });

        long ts;
        try {
            ts = Long.parseLong(tsHeader != null ? tsHeader.trim() : "");
        } catch (NumberFormatException ex) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    null, client.getClientId(), "WEBHOOK_SIGNATURE_INVALID", "HIGH", endpoint, "POST", 401, ip, "BLOCKED",
                    "Missing or malformed X-Timestamp header.");
            throw new AppExceptions.UnauthorizedException("Valid Unix epoch X-Timestamp header is required.", ev.getEventReference());
        }

        long now = Instant.now().getEpochSecond();
        if (Math.abs(now - ts) > MAX_TIMESTAMP_SKEW_SECONDS) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    null, client.getClientId(), "REPLAY_DETECTED", "HIGH", endpoint, "POST", 401, ip, "BLOCKED",
                    "Stale webhook timestamp rejected (skew > " + MAX_TIMESTAMP_SKEW_SECONDS + "s).");
            throw new AppExceptions.UnauthorizedException("Webhook timestamp expired or skewed beyond +/-300 seconds.", ev.getEventReference());
        }

        String expected = computeHmac(ts + "." + (rawBody != null ? rawBody : ""), client.getWebhookSecret());
        boolean match = sigHeader != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), sigHeader.trim().getBytes(StandardCharsets.UTF_8));
        if (!match) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    null, client.getClientId(), "WEBHOOK_SIGNATURE_INVALID", "CRITICAL", endpoint, "POST", 401, ip, "BLOCKED",
                    "HMAC-SHA256 signature mismatch on inbound webhook from " + client.getClientId());
            recordDelivery("INBOUND", client.getClientId(), "signature.failed", endpoint, null, null, 401, false,
                    rawBody, "{\"error\":\"Invalid HMAC signature\"}", 0);
            throw new AppExceptions.UnauthorizedException("Invalid X-Webhook-Signature HMAC.", ev.getEventReference());
        }
        return client;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listClientsSanitized() {
        return clientRepo.findAllByOrderByClientIdAsc().stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("clientId", c.getClientId());
            m.put("clientName", c.getClientName());
            m.put("clientType", c.getClientType());
            m.put("callbackUrl", c.getCallbackUrl());
            m.put("allowedOrigin", c.getAllowedOrigin());
            m.put("active", c.isActive());
            m.put("secretHint", c.getWebhookSecret().substring(0, Math.min(10, c.getWebhookSecret().length())) + "••••");
            return m;
        }).toList();
    }

    @Transactional(readOnly = true)
    public Page<WebhookDelivery> listDeliveries(String clientId, Pageable pageable) {
        if (clientId != null && !clientId.isBlank()) {
            return deliveryRepo.findByClientIdOrderByCreatedAtDesc(clientId.trim(), pageable);
        }
        return deliveryRepo.findAllByOrderByCreatedAtDesc(pageable);
    }

    public String computeHmac(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC computation failed", ex);
        }
    }

    private WebhookDelivery recordDelivery(String direction, String clientId, String eventType, String url,
                                           String orderRef, String paymentRef, int status, boolean sigValid,
                                           String reqBody, String respBody, long latencyMs) {
        WebhookDelivery d = new WebhookDelivery();
        d.setDirection(direction);
        d.setClientId(clientId);
        d.setEventType(eventType);
        d.setTargetUrl(url);
        d.setOrderReference(orderRef);
        d.setPaymentReference(paymentRef);
        d.setHttpStatus(status);
        d.setSignatureValid(sigValid);
        d.setRequestPayload(reqBody);
        d.setResponseBody(respBody);
        d.setLatencyMs(latencyMs);
        return deliveryRepo.save(d);
    }

    private Map<String, Object> buildWebhookOrderResponse(Order o, Payment p, TaxEngineService.TaxCalculationResult taxCalc,
                                                          boolean replay, boolean tampered, String secRef, String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("orderReference", o.getOrderReference());
        out.put("paymentReference", p.getPaymentReference());
        out.put("gatewayOrderId", p.getGatewayOrderId());
        out.put("accountNumber", o.getConsumerAccountNumber());
        out.put("discomCode", o.getDiscomCode());
        out.put("meterType", o.getMeterType());
        out.put("principalAmount", o.getSubtotalAmount());
        out.put("totalTaxAmount", o.getGstAmount());
        out.put("authoritativeAmount", p.getAuthoritativeAmount());
        out.put("currency", p.getCurrency());
        out.put("paymentStatus", p.getStatus());
        out.put("taxLines", taxCalc != null ? taxCalc.taxLines() : parseTaxLines(o.getTaxBreakdownJson()));
        out.put("idempotentReplay", replay);
        out.put("tamperingDetected", tampered);
        out.put("securityEventId", secRef);
        out.put("message", message);
        return out;
    }

    private BigDecimal extractOptionalAmount(JsonNode node) {
        JsonNode amtNode = node.has("amount") ? node.get("amount")
                : node.has("rechargeAmount") ? node.get("rechargeAmount") : null;
        if (amtNode == null || amtNode.isNull() || amtNode.asText().isBlank()) return null;
        try {
            return MoneyUtils.scale(new BigDecimal(amtNode.asText()));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private JsonNode parseJson(String raw) {
        try {
            return objectMapper.readTree(raw);
        } catch (Exception ex) {
            throw new AppExceptions.BadRequestException("Malformed JSON webhook body.");
        }
    }

    private Object parseTaxLines(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, List.class);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String generateStsToken() {
        StringBuilder sb = new StringBuilder();
        for (int g = 0; g < 5; g++) {
            if (g > 0) sb.append('-');
            sb.append(String.format("%04d", secureRandom.nextInt(10000)));
        }
        return sb.toString();
    }

    private String toJson(Object o) {
        try { return objectMapper.writeValueAsString(o); } catch (Exception e) { return "{}"; }
    }

    private String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private long elapsedMs(long startNs) {
        return Math.max(1, (System.nanoTime() - startNs) / 1_000_000L);
    }
}
