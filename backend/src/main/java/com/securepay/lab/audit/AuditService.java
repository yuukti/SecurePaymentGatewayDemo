package com.securepay.lab.audit;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Centralized audit and security event service.
 * Ensures sensitive fields (passwords, JWTs, secrets) are NEVER persisted.
 */
@Service
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository auditEventRepository;
    private final SecurityEventRepository securityEventRepository;
    private final MeterRegistry meterRegistry;

    public AuditService(AuditEventRepository auditEventRepository,
                        SecurityEventRepository securityEventRepository,
                        MeterRegistry meterRegistry) {
        this.auditEventRepository = auditEventRepository;
        this.securityEventRepository = securityEventRepository;
        this.meterRegistry = meterRegistry;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditEvent recordAudit(UUID actorUserId, String actorCode, String action,
                                  String entityType, String entityId, String ipAddress, String metadataJson) {
        AuditEvent ev = new AuditEvent();
        ev.setActorUserId(actorUserId);
        ev.setActorCode(actorCode);
        ev.setAction(action);
        ev.setEntityType(entityType);
        ev.setEntityId(entityId);
        ev.setCorrelationId(MDC.get("correlationId"));
        ev.setIpAddress(ipAddress);
        ev.setMetadataJson(sanitize(metadataJson));
        return auditEventRepository.save(ev);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SecurityEvent recordSecurityEvent(UUID userId, String userCode, String eventType, String severity,
                                             String endpoint, String httpMethod, int httpStatus,
                                             String sourceIp, String detectionResult, String details) {
        SecurityEvent ev = new SecurityEvent();
        ev.setUserId(userId);
        ev.setUserCode(userCode);
        ev.setEventType(eventType);
        ev.setSeverity(severity);
        ev.setEndpoint(endpoint != null ? endpoint : "N/A");
        ev.setHttpMethod(httpMethod != null ? httpMethod : "N/A");
        ev.setHttpStatus(httpStatus);
        ev.setCorrelationId(MDC.get("correlationId"));
        ev.setSourceIp(sourceIp);
        ev.setDetectionResult(detectionResult);
        ev.setRemediationStatus("BLOCKED".equals(detectionResult) ? "MITIGATED" : "REVIEWED");
        ev.setDetails(sanitize(details));
        SecurityEvent saved = securityEventRepository.save(ev);

        meterRegistry.counter("securepay_security_events_total", "type", eventType, "severity", severity).increment();
        if ("JWT_INVALID".equals(eventType) || "LOGIN_FAILURE".equals(eventType)) {
            meterRegistry.counter("securepay_auth_failures_total", "type", eventType).increment();
        }
        if ("PRIVILEGE_ESCALATION".equals(eventType) || "IDOR_ATTEMPT".equals(eventType)) {
            meterRegistry.counter("securepay_authz_failures_total", "type", eventType).increment();
        }

        log.warn("SECURITY_EVENT ref={} type={} severity={} user={} endpoint={} status={} result={}",
                saved.getEventReference(), eventType, severity, userCode, endpoint, httpStatus, detectionResult);
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<SecurityEvent> searchSecurityEvents(String eventType, String severity, String userCode,
                                                    Instant from, Instant to, Pageable pageable) {
        String et = blankToNull(eventType);
        String sev = blankToNull(severity);
        String uc = blankToNull(userCode);
        Specification<SecurityEvent> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (et != null) predicates.add(cb.equal(root.get("eventType"), et));
            if (sev != null) predicates.add(cb.equal(root.get("severity"), sev));
            if (uc != null) predicates.add(cb.equal(root.get("userCode"), uc));
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt"));
        return securityEventRepository.findAll(spec, sorted);
    }

    @Transactional(readOnly = true)
    public Page<SecurityEvent> getUserSecurityEvents(UUID userId, Pageable pageable) {
        return securityEventRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> getAuditEvents(Pageable pageable) {
        return auditEventRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional
    public SecurityEvent updateRemediationStatus(UUID id, String status) {
        SecurityEvent ev = securityEventRepository.findById(id)
                .orElseThrow(() -> new com.securepay.lab.common.AppExceptions.ResourceNotFoundException("Security event not found."));
        ev.setRemediationStatus(status);
        return securityEventRepository.save(ev);
    }

    private String sanitize(String text) {
        if (text == null) return null;
        return text
                .replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9\\-_\\.]+", "$1[REDACTED]")
                .replaceAll("(?i)(\"(?:password|refreshToken|accessToken|secret|cardNumber)\"\\s*:\\s*\")[^\"]+\"", "$1[REDACTED]\"");
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
