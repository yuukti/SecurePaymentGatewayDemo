package com.securepay.lab.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "securepay")
public record SecurePayProperties(
        Jwt jwt,
        Security security,
        Payment payment,
        Lab lab,
        Seed seed
) {
    public record Jwt(
            String issuer,
            String audience,
            long accessExpirationSeconds,
            long refreshExpirationSeconds,
            String privateKeyPath,
            String publicKeyPath
    ) {}

    public record Security(
            List<String> corsAllowedOrigins,
            boolean cookieSecure,
            int maxFailedLogins,
            int lockoutMinutes,
            int rateLimitLoginPerMinute,
            int rateLimitApiPerMinute
    ) {}

    public record Payment(
            String provider,
            String mockWebhookSecret,
            String razorpayKeyId,
            String razorpayKeySecret,
            String razorpayWebhookSecret
    ) {}

    public record Lab(boolean vulnerableMode) {}

    public record Seed(boolean demoAccountsEnabled) {}
}
