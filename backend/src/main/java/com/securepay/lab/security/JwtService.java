package com.securepay.lab.security;

import com.securepay.lab.config.SecurePayProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Asymmetric RS256 JWT issuer and strict verifier.
 * Rejects unsigned ("alg":"none"), HS256-confused, expired, revoked, wrong-issuer, and wrong-audience tokens.
 */
@Service
public class JwtService {

    private final RsaKeyProvider rsaKeyProvider;
    private final SecurePayProperties properties;
    private final TokenBlacklistService blacklistService;

    public JwtService(RsaKeyProvider rsaKeyProvider,
                      SecurePayProperties properties,
                      TokenBlacklistService blacklistService) {
        this.rsaKeyProvider = rsaKeyProvider;
        this.properties = properties;
        this.blacklistService = blacklistService;
    }

    public IssuedToken issueAccessToken(UUID userId, String userCode, String email, Collection<String> roles) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.jwt().accessExpirationSeconds());
        String jti = UUID.randomUUID().toString();

        String token = Jwts.builder()
                .id(jti)
                .subject(userId.toString())
                .issuer(properties.jwt().issuer())
                .audience().add(properties.jwt().audience()).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .claim("userCode", userCode)
                .claim("email", email)
                .claim("roles", List.copyOf(roles))
                .signWith(rsaKeyProvider.getPrivateKey(), Jwts.SIG.RS256)
                .compact();

        return new IssuedToken(token, jti, expiresAt);
    }

    public VerifiedClaims parseAndVerify(String token) {
        Jws<Claims> jws = Jwts.parser()
                .verifyWith(rsaKeyProvider.getPublicKey())
                .requireIssuer(properties.jwt().issuer())
                .requireAudience(properties.jwt().audience())
                .build()
                .parseSignedClaims(token);

        String alg = jws.getHeader().getAlgorithm();
        if (!"RS256".equals(alg)) {
            throw new JwtException("Disallowed JWT signing algorithm: " + alg);
        }

        Claims claims = jws.getPayload();
        String jti = claims.getId();
        if (jti == null || blacklistService.isRevoked(jti)) {
            throw new JwtException("Token has been revoked.");
        }

        UUID userId = UUID.fromString(claims.getSubject());
        String userCode = claims.get("userCode", String.class);
        String email = claims.get("email", String.class);
        @SuppressWarnings("unchecked")
        List<String> roles = claims.get("roles", List.class);
        Instant expiresAt = claims.getExpiration().toInstant();

        return new VerifiedClaims(userId, userCode, email, roles == null ? List.of() : List.copyOf(roles), jti, expiresAt);
    }

    public record IssuedToken(String token, String jti, Instant expiresAt) {}

    public record VerifiedClaims(UUID userId, String userCode, String email, List<String> roles, String jti, Instant expiresAt) {}
}
