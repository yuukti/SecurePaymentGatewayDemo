package com.securepay.lab.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.lab.audit.AuditService;
import com.securepay.lab.audit.SecurityEvent;
import com.securepay.lab.common.ApiErrorResponse;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Validates RS256 JWT tokens from Authorization Bearer header or HttpOnly cookie.
 * When cookie-authenticated on state-changing HTTP methods, enforces X-XSRF-TOKEN double-submit validation.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ACCESS_COOKIE = "sp_access";
    public static final String XSRF_COOKIE = "XSRF-TOKEN";
    public static final String XSRF_HEADER = "X-XSRF-TOKEN";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final JwtService jwtService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtService jwtService, AuditService auditService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();
        if (isPublicPath(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = null;
        boolean authenticatedViaCookie = false;

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            token = authHeader.substring(7).trim();
        } else if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (ACCESS_COOKIE.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    token = cookie.getValue();
                    authenticatedViaCookie = true;
                    break;
                }
            }
        }

        if (token == null || token.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        // Enforce CSRF double-submit protection for cookie-authenticated state-changing calls
        if (authenticatedViaCookie && !SAFE_METHODS.contains(request.getMethod())) {
            String xsrfHeader = request.getHeader(XSRF_HEADER);
            String xsrfCookie = extractCookie(request, XSRF_COOKIE);
            if (xsrfHeader == null || xsrfCookie == null || !xsrfHeader.equals(xsrfCookie)) {
                SecurityEvent ev = auditService.recordSecurityEvent(
                        null, "UNKNOWN", "CSRF_VIOLATION", "HIGH", path, request.getMethod(), 403,
                        request.getRemoteAddr(), "BLOCKED", "Missing or mismatched X-XSRF-TOKEN on cookie-authenticated request"
                );
                writeError(response, 403, "Forbidden", "CSRF_INVALID",
                        "CSRF token validation failed.", path, ev.getEventReference());
                return;
            }
        }

        try {
            JwtService.VerifiedClaims claims = jwtService.parseAndVerify(token);
            AuthenticatedUser principal = new AuthenticatedUser(
                    claims.userId(), claims.userCode(), claims.email(), claims.roles(), claims.jti(), claims.expiresAt()
            );
            UsernamePasswordAuthenticationToken auth =
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
            SecurityContextHolder.getContext().setAuthentication(auth);
            MDC.put("userCode", principal.getUserCode());
            filterChain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
            SecurityEvent ev = auditService.recordSecurityEvent(
                    null, "ANONYMOUS", "JWT_INVALID", "HIGH", path, request.getMethod(), 401,
                    request.getRemoteAddr(), "BLOCKED", "JWT cryptographic or claim validation failed: " + ex.getMessage()
            );
            writeError(response, 401, "Unauthorized", "JWT_INVALID",
                    "Invalid, tampered, expired, or revoked JWT token.", path, ev.getEventReference());
        }
    }

    private boolean isPublicPath(String path) {
        return path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/refresh")
                || path.equals("/api/v1/auth/forgot-password")
                || path.startsWith("/api/v1/payments/webhook/")
                || path.startsWith("/api/v1/integrations/uppcl/")
                || path.startsWith("/api/v1/integrations/webhooks/")
                || path.equals("/api/v1/taxes/active")
                || path.equals("/api/v1/taxes/preview")
                || path.startsWith("/api/lab-vulnerable/")
                || path.startsWith("/actuator/health")
                || path.startsWith("/actuator/prometheus")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }

    private String extractCookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) return null;
        for (Cookie c : request.getCookies()) {
            if (name.equals(c.getName())) return c.getValue();
        }
        return null;
    }

    private void writeError(HttpServletResponse response, int status, String error, String code,
                            String message, String path, String securityEventId) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiErrorResponse body = ApiErrorResponse.withSecurityEvent(
                status, error, code, message, path, MDC.get("correlationId"), securityEventId
        );
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
