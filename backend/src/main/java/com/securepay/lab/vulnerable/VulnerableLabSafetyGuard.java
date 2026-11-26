package com.securepay.lab.vulnerable;

import com.securepay.lab.config.SecurePayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Mandatory startup fail-safe guard.
 * Refuses to boot the application if LAB_VULNERABLE_MODE=true is ever enabled under a production profile.
 */
@Component
public class VulnerableLabSafetyGuard implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(VulnerableLabSafetyGuard.class);

    private final SecurePayProperties properties;
    private final Environment environment;

    public VulnerableLabSafetyGuard(SecurePayProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean isProd = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("production"));

        if (properties.lab().vulnerableMode() && isProd) {
            throw new IllegalStateException(
                    "FATAL SECURITY GUARD: LAB_VULNERABLE_MODE=true is strictly forbidden in production profile! Refusing to start.");
        }

        if (properties.lab().vulnerableMode()) {
            log.warn("========================================================================");
            log.warn(" WARNING: ISOLATED VULNERABLE LAB (/api/lab-vulnerable/**) IS ENABLED");
            log.warn(" Uses synthetic in-memory data ONLY. Never enable in production!");
            log.warn("========================================================================");
        }
    }
}
