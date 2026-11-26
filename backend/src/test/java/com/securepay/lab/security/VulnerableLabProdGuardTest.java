package com.securepay.lab.security;

import com.securepay.lab.config.SecurePayProperties;
import com.securepay.lab.vulnerable.VulnerableLabSafetyGuard;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VulnerableLabProdGuardTest {

    private SecurePayProperties props(boolean vulnMode) {
        return new SecurePayProperties(
                new SecurePayProperties.Jwt("iss", "aud", 900, 604800, "", ""),
                new SecurePayProperties.Security(List.of("https://localhost"), true, 5, 15, 20, 300),
                new SecurePayProperties.Payment("MOCK", "sec", "", "", ""),
                new SecurePayProperties.Lab(vulnMode),
                new SecurePayProperties.Seed(false)
        );
    }

    @Test
    void refusesToStartWhenVulnerableModeEnabledInProdProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        VulnerableLabSafetyGuard guard = new VulnerableLabSafetyGuard(props(true), env);

        assertThatThrownBy(() -> guard.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("LAB_VULNERABLE_MODE=true is strictly forbidden in production");
    }

    @Test
    void startsCleanlyInProdWhenVulnerableModeDisabled() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        VulnerableLabSafetyGuard guard = new VulnerableLabSafetyGuard(props(false), env);

        assertThatCode(() -> guard.run(null)).doesNotThrowAnyException();
    }
}
