package com.securepay.lab.payment;

import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payment Management", description = "Authoritative payment initiation, HMAC cryptographic verification, webhooks, idempotency, reconciliation, and refunds")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/initiate")
    @Operation(summary = "Initiate payment with mandatory Idempotency-Key (backend derives authoritative order amount)")
    public ResponseEntity<PaymentDtos.InitiatePaymentResponse> initiate(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody PaymentDtos.InitiatePaymentRequest req,
            HttpServletRequest httpReq) {
        PaymentDtos.InitiatePaymentResponse res = paymentService.initiatePayment(principal, idempotencyKey, req, httpReq.getRemoteAddr());
        return ResponseEntity.status(res.idempotentReplay() ? HttpStatus.OK : HttpStatus.CREATED).body(res);
    }

    @PostMapping("/{paymentReference}/mock-authorize")
    @Operation(summary = "Simulate trusted Mock Payment Provider authorization returning a provider-signed HMAC token")
    public PaymentGatewayProvider.MockGatewayApproval mockAuthorize(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String paymentReference,
            HttpServletRequest httpReq) {
        return paymentService.authorizeAtMockProvider(principal, paymentReference, httpReq.getRemoteAddr());
    }

    @PostMapping("/verify")
    @Operation(summary = "Verify payment using gateway HMAC signature and authoritative DB amount (rejects untrusted client SUCCESS)")
    public Payment verify(@AuthenticationPrincipal AuthenticatedUser principal,
                          @Valid @RequestBody PaymentDtos.VerifyPaymentRequest req,
                          HttpServletRequest httpReq) {
        return paymentService.verifyPayment(principal, req, httpReq.getRemoteAddr());
    }

    @PostMapping("/webhook/{provider}")
    @Operation(summary = "Authenticated payment provider webhook endpoint verified with X-Webhook-Signature HMAC-SHA256")
    public Payment webhook(@PathVariable String provider,
                           @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
                           @RequestBody String rawPayload,
                           HttpServletRequest httpReq) {
        return paymentService.handleWebhook(provider, rawPayload, signature, httpReq.getRemoteAddr());
    }

    @GetMapping
    @Operation(summary = "List payments (customer sees own; admin sees all)")
    public Page<Payment> list(@AuthenticationPrincipal AuthenticatedUser principal,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "25") int size) {
        return paymentService.listPayments(principal, PageRequest.of(page, Math.min(Math.max(size, 1), 100)));
    }

    @GetMapping("/{paymentReference}")
    @Operation(summary = "Get payment details, event timeline, and refunds (enforces ownership)")
    public PaymentDtos.PaymentDetailResponse detail(@AuthenticationPrincipal AuthenticatedUser principal,
                                                    @PathVariable String paymentReference,
                                                    HttpServletRequest httpReq) {
        return paymentService.getPaymentDetail(principal, paymentReference, httpReq.getRemoteAddr());
    }

    @GetMapping("/{paymentReference}/receipt")
    @Operation(summary = "Get downloadable receipt for verified SUCCESS payment")
    public PaymentDtos.PaymentReceiptResponse receipt(@AuthenticationPrincipal AuthenticatedUser principal,
                                                      @PathVariable String paymentReference,
                                                      HttpServletRequest httpReq) {
        return paymentService.getReceipt(principal, paymentReference, httpReq.getRemoteAddr());
    }

    @PostMapping("/{paymentReference}/reconcile")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reconcile payment record (Admin only)")
    public Payment reconcile(@AuthenticationPrincipal AuthenticatedUser admin,
                             @PathVariable String paymentReference,
                             HttpServletRequest httpReq) {
        return paymentService.reconcilePayment(admin, paymentReference, httpReq.getRemoteAddr());
    }

    @PostMapping("/{paymentReference}/refund")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Initiate refund for a SUCCESS payment (Admin only)")
    public Refund refund(@AuthenticationPrincipal AuthenticatedUser admin,
                         @PathVariable String paymentReference,
                         @Valid @RequestBody PaymentDtos.RefundRequest req,
                         HttpServletRequest httpReq) {
        return paymentService.initiateRefund(admin, paymentReference, req, httpReq.getRemoteAddr());
    }
}
