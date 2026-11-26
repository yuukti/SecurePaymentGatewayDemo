package com.securepay.lab.vulnerable;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ENVIRONMENT B - ISOLATED VULNERABLE DEMONSTRATION LAB (LOCAL ONLY)
 * Disabled by default; requires BOTH securepay.lab.vulnerable-mode=true AND non-prod profile.
 * Uses synthetic in-memory data ONLY — completely isolated from PostgreSQL and real payment gateways.
 */
@RestController
@RequestMapping("/api/lab-vulnerable")
@Profile("!prod & !production")
@ConditionalOnProperty(name = "securepay.lab.vulnerable-mode", havingValue = "true", matchIfMissing = false)
@Tag(name = "Vulnerable Lab (Local Demo Only)", description = "DELIBERATELY VULNERABLE synthetic endpoints disabled by default and unavailable in production")
public class VulnerableLabController {

    private final Map<String, Map<String, Object>> syntheticOrders = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> syntheticUsers = new ConcurrentHashMap<>();

    public VulnerableLabController() {
        syntheticOrders.put("SYN-ORD-1001", new LinkedHashMap<>(Map.of(
                "orderReference", "SYN-ORD-1001", "customerCode", "SYN-CUST-1",
                "product", "Synthetic Premium Service", "expectedAmount", new BigDecimal("1770.00"), "status", "PENDING")));
        syntheticOrders.put("SYN-ORD-1002", new LinkedHashMap<>(Map.of(
                "orderReference", "SYN-ORD-1002", "customerCode", "SYN-CUST-2",
                "product", "Synthetic Enterprise Service", "expectedAmount", new BigDecimal("2950.00"), "status", "PAID")));
        syntheticUsers.put("SYN-CUST-1", new LinkedHashMap<>(Map.of(
                "userCode", "SYN-CUST-1", "fullName", "Synthetic Demo User", "role", "CUSTOMER")));
    }

    @GetMapping("/banner")
    @Operation(summary = "Warning banner confirming isolated local vulnerable lab is active")
    public Map<String, Object> banner() {
        return Map.of(
                "warning", "ISOLATED VULNERABLE LAB ACTIVE - SYNTHETIC DATA ONLY - NEVER ENABLE IN PRODUCTION",
                "isolatedFromDatabase", true,
                "isolatedFromRealGateways", true
        );
    }

    @PostMapping("/payments/pay")
    @Operation(summary = "VULNERABLE DEMO: Blindly trusts client-supplied amount and status=SUCCESS")
    public Map<String, Object> vulnerablePay(@RequestBody Map<String, Object> payload) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("warning", "DELIBERATELY VULNERABLE ENDPOINT (SYNTHETIC ONLY)");
        result.put("vulnerability", "CWE-472 / OWASP API6: Server trusted client-supplied payment amount & status without backend validation.");
        result.put("paymentId", "SYN-PAY-" + UUID.randomUUID().toString().substring(0, 8));
        result.put("acceptedClientAmount", payload.getOrDefault("amount", "1.00"));
        result.put("acceptedClientStatus", payload.getOrDefault("status", "SUCCESS"));
        result.put("acceptedCustomerId", payload.getOrDefault("customerId", "SYN-CUST-1"));
        result.put("timestamp", Instant.now());
        return result;
    }

    @GetMapping("/orders/{orderRef}")
    @Operation(summary = "VULNERABLE DEMO: IDOR / BOLA missing ownership verification on synthetic orders")
    public Map<String, Object> vulnerableGetOrder(@PathVariable String orderRef) {
        Map<String, Object> order = syntheticOrders.getOrDefault(orderRef, syntheticOrders.get("SYN-ORD-1002"));
        Map<String, Object> out = new LinkedHashMap<>(order);
        out.put("warning", "DELIBERATELY VULNERABLE IDOR ENDPOINT (SYNTHETIC ONLY)");
        out.put("vulnerability", "OWASP API1:2023 BOLA/IDOR - Returned another synthetic customer's order without ownership check.");
        return out;
    }

    @PutMapping("/profile")
    @Operation(summary = "VULNERABLE DEMO: Mass-assignment privilege escalation allowing client to overwrite role")
    public Map<String, Object> vulnerableUpdateProfile(@RequestBody Map<String, Object> payload) {
        Map<String, Object> profile = new LinkedHashMap<>(syntheticUsers.get("SYN-CUST-1"));
        profile.putAll(payload);
        profile.put("warning", "DELIBERATELY VULNERABLE MASS-ASSIGNMENT ENDPOINT (SYNTHETIC ONLY)");
        profile.put("vulnerability", "OWASP API3:2023 BOPLA - Allowed client payload to overwrite role property.");
        return profile;
    }
}
