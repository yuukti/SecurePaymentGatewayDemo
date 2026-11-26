package com.securepay.lab.dpdp;

import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dpdp")
@Tag(name = "DPDP & Data Privacy", description = "India DPDP Act 2023 consent management, data principal export/correction/erasure workflows, and retention governance")
public class DpdpController {

    private final DpdpService dpdpService;

    public DpdpController(DpdpService dpdpService) {
        this.dpdpService = dpdpService;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Privacy & consent summary dashboard")
    public Map<String, Object> dashboard(@AuthenticationPrincipal AuthenticatedUser principal) {
        return dpdpService.getPrivacyDashboard(principal);
    }

    @GetMapping("/consents")
    @Operation(summary = "List consent records (own for customer; all for admin)")
    public List<ConsentRecord> listConsents(@AuthenticationPrincipal AuthenticatedUser principal) {
        return dpdpService.listConsents(principal);
    }

    @PostMapping("/consents")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a new timestamped consent record")
    public ConsentRecord grantConsent(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @Valid @RequestBody DpdpService.GrantConsentRequest req,
                                      HttpServletRequest httpReq) {
        return dpdpService.grantConsent(principal, req, httpReq.getRemoteAddr());
    }

    @PostMapping("/consents/{id}/withdraw")
    @Operation(summary = "Withdraw an active consent record")
    public ConsentRecord withdrawConsent(@AuthenticationPrincipal AuthenticatedUser principal,
                                         @PathVariable UUID id,
                                         HttpServletRequest httpReq) {
        return dpdpService.withdrawConsent(principal, id, httpReq.getRemoteAddr());
    }

    @GetMapping("/personal-data")
    @Operation(summary = "View stored personal data for authenticated principal (logs data access audit)")
    public Map<String, Object> viewPersonalData(@AuthenticationPrincipal AuthenticatedUser principal,
                                                HttpServletRequest httpReq) {
        return dpdpService.exportPersonalData(principal, httpReq.getRemoteAddr());
    }

    @GetMapping("/personal-data/export")
    @Operation(summary = "Export personal data bundle in JSON format")
    public Map<String, Object> exportPersonalData(@AuthenticationPrincipal AuthenticatedUser principal,
                                                  HttpServletRequest httpReq) {
        return dpdpService.exportPersonalData(principal, httpReq.getRemoteAddr());
    }

    @GetMapping("/requests")
    @Operation(summary = "List privacy requests (correction, erasure, export, grievance)")
    public List<PrivacyRequest> listRequests(@AuthenticationPrincipal AuthenticatedUser principal) {
        return dpdpService.listPrivacyRequests(principal);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a data principal privacy request")
    public PrivacyRequest submitRequest(@AuthenticationPrincipal AuthenticatedUser principal,
                                        @Valid @RequestBody DpdpService.SubmitPrivacyRequest req,
                                        HttpServletRequest httpReq) {
        return dpdpService.submitPrivacyRequest(principal, req, httpReq.getRemoteAddr());
    }

    @PatchMapping("/requests/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Review/resolve a privacy request with statutory retention hold enforcement (Admin only)")
    public PrivacyRequest reviewRequest(@AuthenticationPrincipal AuthenticatedUser admin,
                                        @PathVariable UUID id,
                                        @Valid @RequestBody DpdpService.ReviewPrivacyRequest req,
                                        HttpServletRequest httpReq) {
        return dpdpService.reviewPrivacyRequest(admin, id, req, httpReq.getRemoteAddr());
    }

    @GetMapping("/retention-policies")
    @Operation(summary = "List data retention policies and processing purpose register")
    public List<RetentionPolicy> listRetentionPolicies() {
        return dpdpService.listRetentionPolicies();
    }

    @PutMapping("/retention-policies/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update retention policy configuration (Admin only; financial/audit auto-delete remains locked)")
    public RetentionPolicy updateRetentionPolicy(@AuthenticationPrincipal AuthenticatedUser admin,
                                                 @PathVariable UUID id,
                                                 @Valid @RequestBody DpdpService.UpdateRetentionPolicyRequest req,
                                                 HttpServletRequest httpReq) {
        return dpdpService.updateRetentionPolicy(admin, id, req, httpReq.getRemoteAddr());
    }
}
