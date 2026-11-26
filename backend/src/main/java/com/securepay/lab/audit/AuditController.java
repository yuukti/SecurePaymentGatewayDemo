package com.securepay.lab.audit;

import com.securepay.lab.auth.LoginAttempt;
import com.securepay.lab.auth.LoginAttemptRepository;
import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit")
@Tag(name = "Audit & Security Events", description = "Sanitized audit logs, security event telemetry, and login attempt history")
public class AuditController {

    private final AuditService auditService;
    private final LoginAttemptRepository loginAttemptRepository;

    public AuditController(AuditService auditService, LoginAttemptRepository loginAttemptRepository) {
        this.auditService = auditService;
        this.loginAttemptRepository = loginAttemptRepository;
    }

    @GetMapping("/security-events")
    @Operation(summary = "List security events (Admin sees all with filters; Customer sees own security notifications)")
    public Page<SecurityEvent> getSecurityEvents(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String userCode,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        if (!principal.isAdmin()) {
            return auditService.getUserSecurityEvents(principal.getId(), PageRequest.of(page, safeSize));
        }
        return auditService.searchSecurityEvents(eventType, severity, userCode, from, to, PageRequest.of(page, safeSize));
    }

    @GetMapping("/events")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List system audit events (Admin only)")
    public Page<AuditEvent> getAuditEvents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return auditService.getAuditEvents(PageRequest.of(page, Math.min(Math.max(size, 1), 100)));
    }

    @GetMapping("/login-attempts")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List recent login attempts (Admin only)")
    public Page<LoginAttempt> getLoginAttempts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return loginAttemptRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, Math.min(Math.max(size, 1), 100)));
    }

    @PatchMapping("/security-events/{id}/remediation")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update security event remediation status (Admin only)")
    public SecurityEvent updateRemediation(@PathVariable UUID id, @RequestBody RemediationRequest req) {
        return auditService.updateRemediationStatus(id, req.status());
    }

    public record RemediationRequest(@NotBlank String status) {}
}
