package com.securepay.lab.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks revoked JWT IDs (JTIs) until their natural expiration time.
 */
@Service
public class TokenBlacklistService {
    private final Map<String, Instant> revokedJtis = new ConcurrentHashMap<>();

    public void revoke(String jti, Instant expiresAt) {
        if (jti != null && !jti.isBlank()) {
            revokedJtis.put(jti, expiresAt != null ? expiresAt : Instant.now().plusSeconds(900));
        }
        cleanupExpired();
    }

    public boolean isRevoked(String jti) {
        if (jti == null) {
            return true;
        }
        Instant exp = revokedJtis.get(jti);
        if (exp == null) {
            return false;
        }
        if (exp.isBefore(Instant.now())) {
            revokedJtis.remove(jti);
            return false;
        }
        return true;
    }

    private void cleanupExpired() {
        Instant now = Instant.now();
        revokedJtis.entrySet().removeIf(e -> e.getValue().isBefore(now));
    }
}
