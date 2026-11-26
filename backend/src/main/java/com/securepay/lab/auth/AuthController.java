package com.securepay.lab.auth;

import com.securepay.lab.config.SecurePayProperties;
import com.securepay.lab.security.AuthenticatedUser;
import com.securepay.lab.security.JwtAuthenticationFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "RS256 JWT login, refresh token rotation, logout revocation, and password management")
public class AuthController {

    private static final String REFRESH_COOKIE = "sp_refresh";

    private final AuthService authService;
    private final SecurePayProperties properties;

    public AuthController(AuthService authService, SecurePayProperties properties) {
        this.authService = authService;
        this.properties = properties;
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and issue RS256 access token + rotating refresh token")
    public ResponseEntity<AuthDtos.AuthResponse> login(@Valid @RequestBody AuthDtos.LoginRequest req,
                                                       HttpServletRequest httpReq,
                                                       HttpServletResponse httpRes) {
        AuthDtos.AuthResponse res = authService.login(req, httpReq.getRemoteAddr(), httpReq.getHeader("User-Agent"));
        setAuthCookies(httpRes, res.accessToken(), res.refreshToken());
        return ResponseEntity.ok(res);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue a fresh RS256 access token")
    public ResponseEntity<AuthDtos.AuthResponse> refresh(@RequestBody(required = false) AuthDtos.RefreshRequest req,
                                                         HttpServletRequest httpReq,
                                                         HttpServletResponse httpRes) {
        String token = (req != null && req.refreshToken() != null && !req.refreshToken().isBlank())
                ? req.refreshToken()
                : extractCookie(httpReq, REFRESH_COOKIE);
        AuthDtos.AuthResponse res = authService.refresh(token, httpReq.getRemoteAddr());
        setAuthCookies(httpRes, res.accessToken(), res.refreshToken());
        return ResponseEntity.ok(res);
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke current JWT and refresh token family, clearing session cookies")
    public ResponseEntity<Map<String, String>> logout(@AuthenticationPrincipal AuthenticatedUser principal,
                                                      @RequestBody(required = false) AuthDtos.RefreshRequest req,
                                                      HttpServletRequest httpReq,
                                                      HttpServletResponse httpRes) {
        String token = (req != null && req.refreshToken() != null) ? req.refreshToken() : extractCookie(httpReq, REFRESH_COOKIE);
        authService.logout(principal, token, httpReq.getRemoteAddr());
        clearAuthCookies(httpRes);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully. Session and tokens revoked."));
    }

    @GetMapping("/me")
    @Operation(summary = "Return authenticated server-side session identity and roles")
    public AuthDtos.UserSessionInfo me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return authService.getCurrentSession(principal);
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change password for authenticated user and revoke existing refresh tokens")
    public ResponseEntity<Map<String, String>> changePassword(@AuthenticationPrincipal AuthenticatedUser principal,
                                                              @Valid @RequestBody AuthDtos.ChangePasswordRequest req,
                                                              HttpServletRequest httpReq) {
        authService.changePassword(principal, req, httpReq.getRemoteAddr());
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Initiate account-enumeration-safe password reset workflow")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody AuthDtos.ForgotPasswordRequest req,
                                                              HttpServletRequest httpReq) {
        authService.requestPasswordReset(req, httpReq.getRemoteAddr());
        return ResponseEntity.ok(Map.of("message",
                "If an active account matches that email, password reset instructions have been logged for the demo administrator."));
    }

    private void setAuthCookies(HttpServletResponse response, String accessToken, String refreshToken) {
        boolean secure = properties.security().cookieSecure();
        ResponseCookie accessCookie = ResponseCookie.from(JwtAuthenticationFilter.ACCESS_COOKIE, accessToken)
                .httpOnly(true).secure(secure).sameSite("Strict").path("/")
                .maxAge(properties.jwt().accessExpirationSeconds()).build();
        ResponseCookie refreshCookie = ResponseCookie.from(REFRESH_COOKIE, refreshToken)
                .httpOnly(true).secure(secure).sameSite("Strict").path("/api/v1/auth")
                .maxAge(properties.jwt().refreshExpirationSeconds()).build();
        ResponseCookie xsrfCookie = ResponseCookie.from(JwtAuthenticationFilter.XSRF_COOKIE, UUID.randomUUID().toString())
                .httpOnly(false).secure(secure).sameSite("Strict").path("/")
                .maxAge(properties.jwt().accessExpirationSeconds()).build();

        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, xsrfCookie.toString());
    }

    private void clearAuthCookies(HttpServletResponse response) {
        boolean secure = properties.security().cookieSecure();
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(JwtAuthenticationFilter.ACCESS_COOKIE, "")
                .httpOnly(true).secure(secure).sameSite("Strict").path("/").maxAge(0).build().toString());
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true).secure(secure).sameSite("Strict").path("/api/v1/auth").maxAge(0).build().toString());
    }

    private String extractCookie(HttpServletRequest req, String name) {
        if (req.getCookies() == null) return null;
        for (Cookie c : req.getCookies()) {
            if (name.equals(c.getName())) return c.getValue();
        }
        return null;
    }
}
