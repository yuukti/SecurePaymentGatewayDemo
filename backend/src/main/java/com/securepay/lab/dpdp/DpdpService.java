package com.securepay.lab.dpdp;

import com.securepay.lab.audit.AuditEventRepository;
import com.securepay.lab.audit.AuditService;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.order.OrderRepository;
import com.securepay.lab.payment.PaymentRepository;
import com.securepay.lab.security.AuthenticatedUser;
import com.securepay.lab.user.User;
import com.securepay.lab.user.UserDtos;
import com.securepay.lab.user.UserRepository;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * India DPDP Act 2023 technical controls: consent lifecycle, data principal rights,
 * statutory retention holds on financial/audit data, and data access auditing.
 */
@Service
public class DpdpService {

    private static final Set<String> VALID_REQUEST_TYPES = Set.of(
            "DATA_EXPORT", "DATA_CORRECTION", "DATA_ERASURE", "GRIEVANCE"
    );

    private final ConsentRecordRepository consentRepo;
    private final PrivacyRequestRepository requestRepo;
    private final RetentionPolicyRepository retentionRepo;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final AuditEventRepository auditEventRepository;
    private final AuditService auditService;

    public DpdpService(ConsentRecordRepository consentRepo,
                       PrivacyRequestRepository requestRepo,
                       RetentionPolicyRepository retentionRepo,
                       UserRepository userRepository,
                       OrderRepository orderRepository,
                       PaymentRepository paymentRepository,
                       AuditEventRepository auditEventRepository,
                       AuditService auditService) {
        this.consentRepo = consentRepo;
        this.requestRepo = requestRepo;
        this.retentionRepo = retentionRepo;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.auditEventRepository = auditEventRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPrivacyDashboard(AuthenticatedUser principal) {
        Map<String, Object> dash = new LinkedHashMap<>();
        if (principal.isAdmin()) {
            dash.put("totalConsents", consentRepo.count());
            dash.put("activeConsents", consentRepo.countByStatus("GRANTED"));
            dash.put("withdrawnConsents", consentRepo.countByStatus("WITHDRAWN"));
            dash.put("pendingCorrectionRequests", requestRepo.countByRequestTypeAndStatus("DATA_CORRECTION", "PENDING"));
            dash.put("pendingErasureRequests", requestRepo.countByRequestTypeAndStatus("DATA_ERASURE", "PENDING"));
            dash.put("dataAccessEventsCount", auditEventRepository.count());
        } else {
            List<ConsentRecord> mine = consentRepo.findByUserIdOrderByCreatedAtDesc(principal.getId());
            dash.put("totalConsents", mine.size());
            dash.put("activeConsents", consentRepo.countByUserIdAndStatus(principal.getId(), "GRANTED"));
            dash.put("withdrawnConsents", consentRepo.countByUserIdAndStatus(principal.getId(), "WITHDRAWN"));
            dash.put("pendingCorrectionRequests", requestRepo.countByUserIdAndRequestTypeAndStatus(principal.getId(), "DATA_CORRECTION", "PENDING"));
            dash.put("pendingErasureRequests", requestRepo.countByUserIdAndRequestTypeAndStatus(principal.getId(), "DATA_ERASURE", "PENDING"));
            dash.put("dataAccessEventsCount", auditEventRepository.findByActorUserIdOrderByCreatedAtDesc(principal.getId(), PageRequest.of(0, 1)).getTotalElements());
        }
        dash.put("retentionPolicies", retentionRepo.findAllByOrderByDataCategoryAsc());
        dash.put("complianceNotice", "Technical controls aligned with India DPDP Act 2023. Full legal compliance also requires organizational policies, DPO/consent-manager governance, and formal assessment.");
        return dash;
    }

    @Transactional(readOnly = true)
    public List<ConsentRecord> listConsents(AuthenticatedUser principal) {
        return principal.isAdmin()
                ? consentRepo.findAllByOrderByCreatedAtDesc()
                : consentRepo.findByUserIdOrderByCreatedAtDesc(principal.getId());
    }

    @Transactional
    public ConsentRecord grantConsent(AuthenticatedUser principal, GrantConsentRequest req, String ip) {
        ConsentRecord rec = new ConsentRecord();
        rec.setUserId(principal.getId());
        rec.setPurposeCode(req.purposeCode().trim().toUpperCase());
        rec.setPurposeDescription(req.purposeDescription().trim());
        rec.setConsentVersion(req.consentVersion() != null && !req.consentVersion().isBlank() ? req.consentVersion().trim() : "v1.0");
        rec.setCollectionChannel(req.collectionChannel() != null && !req.collectionChannel().isBlank() ? req.collectionChannel().trim() : "WEB_UI");
        rec.setStatus("GRANTED");
        ConsentRecord saved = consentRepo.save(rec);

        auditService.recordAudit(principal.getId(), principal.getUserCode(), "DPDP_CONSENT_GRANTED",
                "CONSENT", saved.getId().toString(), ip,
                "{\"purpose\":\"" + saved.getPurposeCode() + "\",\"version\":\"" + saved.getConsentVersion() + "\"}");
        return saved;
    }

    @Transactional
    public ConsentRecord withdrawConsent(AuthenticatedUser principal, UUID consentId, String ip) {
        ConsentRecord rec = consentRepo.findById(consentId)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Consent record not found."));
        if (!principal.isAdmin() && !rec.getUserId().equals(principal.getId())) {
            throw new AppExceptions.ForbiddenAccessException("Cannot withdraw another user's consent record.");
        }
        rec.setStatus("WITHDRAWN");
        rec.setWithdrawnAt(Instant.now());
        ConsentRecord saved = consentRepo.save(rec);

        auditService.recordAudit(principal.getId(), principal.getUserCode(), "DPDP_CONSENT_WITHDRAWN",
                "CONSENT", saved.getId().toString(), ip, "{\"purpose\":\"" + saved.getPurposeCode() + "\"}");
        return saved;
    }

    @Transactional
    public Map<String, Object> exportPersonalData(AuthenticatedUser principal, String ip) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found."));

        Map<String, Object> export = new LinkedHashMap<>();
        export.put("exportedAtUtc", Instant.now());
        export.put("profile", UserDtos.UserResponse.from(user));
        export.put("consents", consentRepo.findByUserIdOrderByCreatedAtDesc(principal.getId()));
        export.put("privacyRequests", requestRepo.findByUserIdOrderByCreatedAtDesc(principal.getId()));
        export.put("ordersCount", orderRepository.countByCustomerId(principal.getId()));
        export.put("orders", orderRepository.findByCustomerIdOrderByCreatedAtDesc(principal.getId(), PageRequest.of(0, 100)).getContent());
        export.put("payments", paymentRepository.findByCustomerIdOrderByCreatedAtDesc(principal.getId(), PageRequest.of(0, 100)).getContent());
        export.put("retentionPolicies", retentionRepo.findAllByOrderByDataCategoryAsc());

        auditService.recordAudit(principal.getId(), principal.getUserCode(), "DPDP_PERSONAL_DATA_ACCESSED_EXPORTED",
                "USER", principal.getUserCode(), ip, "{}");
        return export;
    }

    @Transactional(readOnly = true)
    public List<PrivacyRequest> listPrivacyRequests(AuthenticatedUser principal) {
        return principal.isAdmin()
                ? requestRepo.findAllByOrderByCreatedAtDesc()
                : requestRepo.findByUserIdOrderByCreatedAtDesc(principal.getId());
    }

    @Transactional
    public PrivacyRequest submitPrivacyRequest(AuthenticatedUser principal, SubmitPrivacyRequest req, String ip) {
        String type = req.requestType().trim().toUpperCase();
        if (!VALID_REQUEST_TYPES.contains(type)) {
            throw new AppExceptions.BadRequestException("Invalid privacy request type. Allowed: " + VALID_REQUEST_TYPES);
        }
        PrivacyRequest pr = new PrivacyRequest();
        pr.setUserId(principal.getId());
        pr.setRequestType(type);
        pr.setRequestDetails(req.requestDetails().trim());
        pr.setStatus("PENDING");

        // Automatically flag statutory financial retention hold on erasure requests if financial records exist
        if ("DATA_ERASURE".equals(type) && orderRepository.countByCustomerId(principal.getId()) > 0) {
            pr.setLegalRetentionHold(true);
            pr.setResolutionNotes("Statutory retention notice: non-essential PII can be erased, while GST/order/payment & audit records are preserved under Indian tax/CERT-In retention obligations.");
        }

        PrivacyRequest saved = requestRepo.save(pr);
        auditService.recordAudit(principal.getId(), principal.getUserCode(), "DPDP_PRIVACY_REQUEST_SUBMITTED",
                "PRIVACY_REQUEST", saved.getRequestReference(), ip,
                "{\"type\":\"" + type + "\",\"legalRetentionHold\":" + saved.isLegalRetentionHold() + "}");
        return saved;
    }

    @Transactional
    public PrivacyRequest reviewPrivacyRequest(AuthenticatedUser admin, UUID requestId, ReviewPrivacyRequest req, String ip) {
        PrivacyRequest pr = requestRepo.findById(requestId)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Privacy request not found."));
        String nextStatus = req.status().trim().toUpperCase();
        pr.setReviewedBy(admin.getId());
        pr.setResolutionNotes(req.resolutionNotes());
        pr.setResolvedAt(Instant.now());

        // Enforce legal retention rule: financial & audit records are NEVER auto-deleted on erasure
        if ("DATA_ERASURE".equals(pr.getRequestType()) && "COMPLETED".equals(nextStatus) && pr.isLegalRetentionHold()) {
            pr.setStatus("PARTIALLY_COMPLETED");
            pr.setResolutionNotes((req.resolutionNotes() != null ? req.resolutionNotes() + " | " : "") +
                    "Profile contact fields anonymized; financial orders/payments and security audit logs retained per statutory legal hold.");
            userRepository.findById(pr.getUserId()).ifPresent(u -> {
                u.setPhone(null);
                u.setAddress("[ERASED_PER_DPDP_REQUEST]");
                userRepository.save(u);
            });
        } else {
            pr.setStatus(nextStatus);
        }

        PrivacyRequest saved = requestRepo.save(pr);
        auditService.recordAudit(admin.getId(), admin.getUserCode(), "DPDP_PRIVACY_REQUEST_REVIEWED",
                "PRIVACY_REQUEST", saved.getRequestReference(), ip, "{\"status\":\"" + saved.getStatus() + "\"}");
        return saved;
    }

    @Transactional(readOnly = true)
    public List<RetentionPolicy> listRetentionPolicies() {
        return retentionRepo.findAllByOrderByDataCategoryAsc();
    }

    @Transactional
    public RetentionPolicy updateRetentionPolicy(AuthenticatedUser admin, UUID id, UpdateRetentionPolicyRequest req, String ip) {
        RetentionPolicy rp = retentionRepo.findById(id)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Retention policy not found."));
        rp.setRetentionDays(req.retentionDays());
        rp.setLegalBasis(req.legalBasis().trim());
        // Prevent enabling auto-delete on statutory financial/audit categories
        if ("FINANCIAL_ORDERS_PAYMENTS".equals(rp.getDataCategory()) || "SECURITY_AND_AUDIT_LOGS".equals(rp.getDataCategory())) {
            rp.setAutoDeleteAllowed(false);
        } else {
            rp.setAutoDeleteAllowed(req.autoDeleteAllowed());
        }
        rp.setDescription(req.description().trim());
        RetentionPolicy saved = retentionRepo.save(rp);
        auditService.recordAudit(admin.getId(), admin.getUserCode(), "DPDP_RETENTION_POLICY_UPDATED",
                "RETENTION_POLICY", saved.getDataCategory(), ip, "{\"retentionDays\":" + saved.getRetentionDays() + "}");
        return saved;
    }

    public record GrantConsentRequest(
            @NotBlank @Size(max = 64) String purposeCode,
            @NotBlank @Size(max = 500) String purposeDescription,
            String consentVersion,
            String collectionChannel
    ) {}

    public record SubmitPrivacyRequest(
            @NotBlank String requestType,
            @NotBlank @Size(max = 2000) String requestDetails
    ) {}

    public record ReviewPrivacyRequest(
            @NotBlank String status,
            @Size(max = 2000) String resolutionNotes
    ) {}

    public record UpdateRetentionPolicyRequest(
            @Min(30) int retentionDays,
            @NotBlank @Size(max = 255) String legalBasis,
            boolean autoDeleteAllowed,
            @NotBlank @Size(max = 2000) String description
    ) {}
}
