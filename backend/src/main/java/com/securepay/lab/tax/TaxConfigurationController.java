package com.securepay.lab.tax;

import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/taxes")
@Tag(name = "Configurable Tax Engine", description = "Admin-configurable multi-tax & levy rules (GST, State Electricity Duty, Cess, Convenience Fee) computed with BigDecimal")
public class TaxConfigurationController {

    private final TaxEngineService taxEngineService;

    public TaxConfigurationController(TaxEngineService taxEngineService) {
        this.taxEngineService = taxEngineService;
    }

    @GetMapping("/active")
    @Operation(summary = "List active tax rules for a given scope (POSTPAID_BILL, PREPAID_RECHARGE, SERVICE_ORDER, ALL)")
    public List<TaxConfiguration> listActive(@RequestParam(defaultValue = "ALL") String scope) {
        return taxEngineService.listActiveForScope(scope);
    }

    @GetMapping("/preview")
    @Operation(summary = "Preview itemized server-side multi-tax calculation for any principal amount and scope")
    public TaxEngineService.TaxCalculationResult preview(@RequestParam BigDecimal principal,
                                                         @RequestParam(defaultValue = "POSTPAID_BILL") String scope) {
        return taxEngineService.calculateTaxes(principal, scope);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List all tax configurations (Admin only)")
    public List<TaxConfiguration> listAll() {
        return taxEngineService.listAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a new configurable tax or levy rule (Admin only)")
    public TaxConfiguration create(@AuthenticationPrincipal AuthenticatedUser admin,
                                   @Valid @RequestBody TaxEngineService.TaxRequest req,
                                   HttpServletRequest httpReq) {
        return taxEngineService.createTax(admin, req, httpReq.getRemoteAddr());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update an existing tax configuration (Admin only)")
    public TaxConfiguration update(@AuthenticationPrincipal AuthenticatedUser admin,
                                   @PathVariable UUID id,
                                   @Valid @RequestBody TaxEngineService.TaxRequest req,
                                   HttpServletRequest httpReq) {
        return taxEngineService.updateTax(admin, id, req, httpReq.getRemoteAddr());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Enable or disable a tax rule (Admin only)")
    public TaxConfiguration toggle(@AuthenticationPrincipal AuthenticatedUser admin,
                                   @PathVariable UUID id,
                                   @RequestBody ToggleRequest req,
                                   HttpServletRequest httpReq) {
        return taxEngineService.toggleTax(admin, id, req.active(), httpReq.getRemoteAddr());
    }

    public record ToggleRequest(boolean active) {}
}
