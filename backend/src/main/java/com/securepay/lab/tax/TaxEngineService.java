package com.securepay.lab.tax;

import com.securepay.lab.audit.AuditService;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.common.MoneyUtils;
import com.securepay.lab.security.AuthenticatedUser;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Product-grade configurable multi-tax engine.
 * Supports arbitrary active PERCENTAGE and FLAT taxes/levies (GST, Electricity Duty, Cess, Surcharges)
 * computed strictly with BigDecimal on the server.
 */
@Service
public class TaxEngineService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final Set<String> VALID_SCOPES = Set.of("ALL_UTILITY", "POSTPAID_BILL", "PREPAID_RECHARGE", "SERVICE_ORDER");
    private static final Set<String> VALID_TYPES = Set.of("PERCENTAGE", "FLAT");

    private final TaxConfigurationRepository taxRepo;
    private final AuditService auditService;

    public TaxEngineService(TaxConfigurationRepository taxRepo, AuditService auditService) {
        this.taxRepo = taxRepo;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<TaxConfiguration> listAll() {
        return taxRepo.findAllByOrderByTaxCodeAsc();
    }

    @Transactional(readOnly = true)
    public List<TaxConfiguration> listActiveForScope(String scope) {
        List<String> scopes = switch (scope) {
            case "POSTPAID_BILL" -> List.of("ALL_UTILITY", "POSTPAID_BILL");
            case "PREPAID_RECHARGE" -> List.of("ALL_UTILITY", "PREPAID_RECHARGE");
            case "SERVICE_ORDER" -> List.of("SERVICE_ORDER");
            default -> List.of("ALL_UTILITY", "POSTPAID_BILL", "PREPAID_RECHARGE", "SERVICE_ORDER");
        };
        return taxRepo.findByActiveTrueAndApplicableScopeInOrderByTaxCodeAsc(scopes);
    }

    @Transactional(readOnly = true)
    public TaxCalculationResult calculateTaxes(BigDecimal principalAmount, String scope) {
        BigDecimal scaledPrincipal = MoneyUtils.scale(principalAmount);
        List<TaxConfiguration> rules = listActiveForScope(scope);
        List<TaxLineItem> lines = new ArrayList<>();
        BigDecimal totalTax = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (TaxConfiguration rule : rules) {
            BigDecimal amount;
            if ("FLAT".equalsIgnoreCase(rule.getCalculationType())) {
                amount = MoneyUtils.scale(rule.getRate());
            } else {
                amount = scaledPrincipal.multiply(rule.getRate()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            }
            lines.add(new TaxLineItem(
                    rule.getTaxCode(), rule.getTaxName(), rule.getCalculationType(),
                    rule.getRate().setScale(2, RoundingMode.HALF_UP), amount
            ));
            totalTax = totalTax.add(amount);
        }

        BigDecimal grandTotal = MoneyUtils.scale(scaledPrincipal.add(totalTax));
        return new TaxCalculationResult(scaledPrincipal, MoneyUtils.scale(totalTax), grandTotal, lines);
    }

    @Transactional
    public TaxConfiguration createTax(AuthenticatedUser admin, TaxRequest req, String ip) {
        String code = req.taxCode().trim().toUpperCase();
        validateScopeAndType(req.applicableScope(), req.calculationType());
        if (taxRepo.existsByTaxCodeIgnoreCase(code)) {
            throw new AppExceptions.ConflictException("Tax code already exists: " + code);
        }
        TaxConfiguration tc = new TaxConfiguration();
        tc.setTaxCode(code);
        tc.setTaxName(req.taxName().trim());
        tc.setApplicableScope(req.applicableScope().trim().toUpperCase());
        tc.setCalculationType(req.calculationType().trim().toUpperCase());
        tc.setRate(req.rate().setScale(4, RoundingMode.HALF_UP));
        tc.setActive(req.active());
        tc.setDescription(req.description().trim());
        TaxConfiguration saved = taxRepo.save(tc);

        auditService.recordAudit(admin.getId(), admin.getUserCode(), "TAX_RULE_CREATED",
                "TAX_CONFIGURATION", saved.getTaxCode(), ip,
                "{\"type\":\"" + saved.getCalculationType() + "\",\"rate\":" + saved.getRate() + ",\"active\":" + saved.isActive() + "}");
        return saved;
    }

    @Transactional
    public TaxConfiguration updateTax(AuthenticatedUser admin, UUID id, TaxRequest req, String ip) {
        validateScopeAndType(req.applicableScope(), req.calculationType());
        TaxConfiguration tc = taxRepo.findById(id)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Tax configuration not found."));
        tc.setTaxName(req.taxName().trim());
        tc.setApplicableScope(req.applicableScope().trim().toUpperCase());
        tc.setCalculationType(req.calculationType().trim().toUpperCase());
        tc.setRate(req.rate().setScale(4, RoundingMode.HALF_UP));
        tc.setActive(req.active());
        tc.setDescription(req.description().trim());
        TaxConfiguration saved = taxRepo.save(tc);

        auditService.recordAudit(admin.getId(), admin.getUserCode(), "TAX_RULE_UPDATED",
                "TAX_CONFIGURATION", saved.getTaxCode(), ip,
                "{\"rate\":" + saved.getRate() + ",\"active\":" + saved.isActive() + "}");
        return saved;
    }

    @Transactional
    public TaxConfiguration toggleTax(AuthenticatedUser admin, UUID id, boolean active, String ip) {
        TaxConfiguration tc = taxRepo.findById(id)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Tax configuration not found."));
        tc.setActive(active);
        TaxConfiguration saved = taxRepo.save(tc);
        auditService.recordAudit(admin.getId(), admin.getUserCode(),
                active ? "TAX_RULE_ENABLED" : "TAX_RULE_DISABLED",
                "TAX_CONFIGURATION", saved.getTaxCode(), ip, "{\"active\":" + active + "}");
        return saved;
    }

    private void validateScopeAndType(String scope, String type) {
        if (scope == null || !VALID_SCOPES.contains(scope.trim().toUpperCase())) {
            throw new AppExceptions.BadRequestException("Invalid applicableScope. Allowed: " + VALID_SCOPES);
        }
        if (type == null || !VALID_TYPES.contains(type.trim().toUpperCase())) {
            throw new AppExceptions.BadRequestException("Invalid calculationType. Allowed: " + VALID_TYPES);
        }
    }

    public record TaxLineItem(String taxCode, String taxName, String calculationType, BigDecimal rate, BigDecimal amount) {}
    public record TaxCalculationResult(BigDecimal principalAmount, BigDecimal totalTaxAmount, BigDecimal grandTotal, List<TaxLineItem> taxLines) {}

    public record TaxRequest(
            @NotBlank @Size(max = 48) String taxCode,
            @NotBlank @Size(max = 120) String taxName,
            @NotBlank String applicableScope,
            @NotBlank String calculationType,
            @NotNull @DecimalMin("0.0000") @DecimalMax("100000.0000") BigDecimal rate,
            boolean active,
            @NotBlank @Size(max = 500) String description
    ) {}
}
