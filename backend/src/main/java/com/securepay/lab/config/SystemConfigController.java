package com.securepay.lab.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System Configuration", description = "Non-secret runtime security posture and configuration metadata")
public class SystemConfigController {

    private final SecurePayProperties properties;
    private final Environment environment;
    private final boolean swaggerEnabled;

    public SystemConfigController(SecurePayProperties properties,
                                  Environment environment,
                                  @Value("${springdoc.swagger-ui.enabled:true}") boolean swaggerEnabled) {
        this.properties = properties;
        this.environment = environment;
        this.swaggerEnabled = swaggerEnabled;
    }

    @GetMapping("/config")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get sanitized system security configuration summary (never exposes secrets)")
    public Map<String, Object> getSystemConfig() {
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("application", "SecurePay Integrity Lab");
        cfg.put("activeProfiles", Arrays.asList(environment.getActiveProfiles()));
        cfg.put("jwtAlgorithm", "RS256 (Asymmetric 2048-bit RSA)");
        cfg.put("jwtIssuer", properties.jwt().issuer());
        cfg.put("jwtAudience", properties.jwt().audience());
        cfg.put("accessTokenTtlSeconds", properties.jwt().accessExpirationSeconds());
        cfg.put("refreshTokenRotation", true);
        cfg.put("passwordHashing", "BCrypt (strength 12)");
        cfg.put("tlsPolicy", "TLS 1.3 Strict (Nginx Reverse Proxy, SSLv2/v3/TLS1.0/1.1/1.2 disabled, 0-RTT off)");
        cfg.put("paymentProvider", properties.payment().provider());
        cfg.put("swaggerEnabled", swaggerEnabled);
        cfg.put("vulnerableLabEnabled", properties.lab().vulnerableMode());
        cfg.put("maxFailedLoginsBeforeLockout", properties.security().maxFailedLogins());
        cfg.put("lockoutDurationMinutes", properties.security().lockoutMinutes());
        cfg.put("databaseEngine", "PostgreSQL 17 (Flyway Managed, Internal Network Isolated)");
        return cfg;
    }
}
