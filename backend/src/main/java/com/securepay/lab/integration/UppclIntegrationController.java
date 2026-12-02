package com.securepay.lab.integration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/integrations")
@Tag(name = "UPPCL Consumers & External Webhooks", description = "125 UPPCL 5-DISCOM electricity consumers, HMAC-signed inbound order/payment webhook, and outbound callback delivery log")
public class UppclIntegrationController {

    private final UppclIntegrationService service;

    public UppclIntegrationController(UppclIntegrationService service) {
        this.service = service;
    }

    @GetMapping("/uppcl/summary")
    @Operation(summary = "Get UPPCL consumer counts grouped by all 5 DISCOMs (DVVNL, MVVNL, PVVNL, PUVVNL, KESCO)")
    public Map<String, Object> summary() {
        return service.getDiscomSummary();
    }

    @GetMapping("/uppcl/consumers")
    @Operation(summary = "Search and filter 125 synthetic UPPCL electricity consumers by DISCOM, division, meterType (POSTPAID/PREPAID)")
    public Page<ElectricityConsumer> listConsumers(
            @RequestParam(required = false) String discom,
            @RequestParam(required = false) String division,
            @RequestParam(required = false) String meterType,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return service.listConsumers(discom, division, meterType, search, PageRequest.of(page, Math.min(Math.max(size, 1), 150)));
    }

    @GetMapping("/uppcl/consumers/{accountNumber}")
    @Operation(summary = "Fetch authoritative bill/balance and live multi-tax calculation for a UPPCL consumer account")
    public Map<String, Object> consumerDetail(@PathVariable String accountNumber) {
        return service.getConsumerBillDetail(accountNumber);
    }

    @PostMapping("/webhooks/create-order-payment")
    @Operation(summary = "Signed Inbound Webhook: Create authoritative Order + Payment from Angular BFF, PHP Server, or Mobile App")
    public ResponseEntity<Map<String, Object>> createOrderPaymentWebhook(
            @RequestHeader("X-Client-Id") String clientId,
            @RequestHeader("X-Timestamp") String timestamp,
            @RequestHeader("X-Webhook-Signature") String signature,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody String rawBody,
            HttpServletRequest httpReq) {
        Map<String, Object> res = service.createOrderAndPaymentViaWebhook(
                clientId, timestamp, signature, idempotencyKey, rawBody, httpReq.getRemoteAddr());
        boolean replay = Boolean.TRUE.equals(res.get("idempotentReplay"));
        return ResponseEntity.status(replay ? HttpStatus.OK : HttpStatus.CREATED).body(res);
    }

    @PostMapping("/webhooks/complete-mock-payment")
    @Operation(summary = "Signed Inbound Webhook: Complete mock payment settlement, update UPPCL bill/STS token, and fire outbound callback webhook")
    public Map<String, Object> completeMockPaymentWebhook(
            @RequestHeader("X-Client-Id") String clientId,
            @RequestHeader("X-Timestamp") String timestamp,
            @RequestHeader("X-Webhook-Signature") String signature,
            @RequestBody String rawBody,
            HttpServletRequest httpReq) {
        return service.completeMockPaymentViaWebhook(clientId, timestamp, signature, rawBody, httpReq.getRemoteAddr());
    }

    @GetMapping("/clients")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List registered external integration partner clients (secrets masked)")
    public List<Map<String, Object>> listClients() {
        return service.listClientsSanitized();
    }

    @GetMapping("/deliveries")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List inbound and outbound webhook delivery audit ledger")
    public Page<WebhookDelivery> listDeliveries(
            @RequestParam(required = false) String clientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return service.listDeliveries(clientId, PageRequest.of(page, Math.min(Math.max(size, 1), 100)));
    }
}
