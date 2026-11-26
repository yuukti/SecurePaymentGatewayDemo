package com.securepay.lab.auth;

import com.securepay.lab.audit.AuditService;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.config.SecurePayProperties;
import com.securepay.lab.security.AuthenticatedUser;
import com.securepay.lab.security.JwtService;
import com.securepay.lab.security.TokenBlacklistService;
import com.securepay.lab.user.Role;
import com.securepay.lab.user.User;
import com.securepay.lab.user.UserRepository;
import org.slf4j.MDC;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginAttemptRepository loginAttemptRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;
    private final AuditService auditService;
    private final SecurePayProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       LoginAttemptRepository loginAttemptRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       TokenBlacklistService tokenBlacklistService,
                       AuditService auditService,
                       SecurePayProperties properties) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.loginAttemptRepository = loginAttemptRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.auditService = auditService;
        this.properties = properties;
    }

    @Transactional(noRollbackFor = {AppExceptions.UnauthorizedException.class, AppExceptions.AccountLockedException.class, AppExceptions.ForbiddenAccessException.class})
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest req, String ipAddress, String userAgent) {
        String email = req.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);

        if (user == null || user.getDeletedAt() != null) {
            recordAttempt(email, null, false, "INVALID_CREDENTIALS", ipAddress, userAgent);
            auditService.recordSecurityEvent(null, "UNKNOWN", "LOGIN_FAILURE", "MEDIUM",
                    "/api/v1/auth/login", "POST", 401, ipAddress, "BLOCKED", "Login attempt for unknown account");
            throw new AppExceptions.UnauthorizedException("Invalid email or password.");
        }

        if (!user.isActive()) {
            recordAttempt(email, user.getId(), false, "ACCOUNT_INACTIVE", ipAddress, userAgent);
            throw new AppExceptions.ForbiddenAccessException("Account is deactivated. Contact administrator.");
        }

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            recordAttempt(email, user.getId(), false, "ACCOUNT_LOCKED", ipAddress, userAgent);
            auditService.recordSecurityEvent(user.getId(), user.getUserCode(), "ACCOUNT_LOCKED", "HIGH",
                    "/api/v1/auth/login", "POST", 423, ipAddress, "BLOCKED", "Login attempted on locked account");
            throw new AppExceptions.AccountLockedException("Account is temporarily locked due to repeated failed logins.");
        }

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            int failures = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(failures);
            int maxFailures = Math.max(3, properties.security().maxFailedLogins());
            if (failures >= maxFailures) {
                user.setLockedUntil(Instant.now().plus(properties.security().lockoutMinutes(), ChronoUnit.MINUTES));
                auditService.recordSecurityEvent(user.getId(), user.getUserCode(), "ACCOUNT_LOCKED", "HIGH",
                        "/api/v1/auth/login", "POST", 423, ipAddress, "BLOCKED",
                        "Account locked after " + failures + " consecutive failed login attempts.");
            } else {
                auditService.recordSecurityEvent(user.getId(), user.getUserCode(), "LOGIN_FAILURE", "MEDIUM",
                        "/api/v1/auth/login", "POST", 401, ipAddress, "BLOCKED",
                        "Invalid password attempt (" + failures + "/" + maxFailures + ").");
            }
            userRepository.save(user);
            recordAttempt(email, user.getId(), false, "INVALID_CREDENTIALS", ipAddress, userAgent);
            throw new AppExceptions.UnauthorizedException("Invalid email or password.");
        }

        // Success
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        recordAttempt(email, user.getId(), true, null, ipAddress, userAgent);

        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        JwtService.IssuedToken access = jwtService.issueAccessToken(user.getId(), user.getUserCode(), user.getEmail(), roles);
        String rawRefresh = createRefreshToken(user.getId(), UUID.randomUUID());

        auditService.recordAudit(user.getId(), user.getUserCode(), "USER_LOGIN", "USER", user.getUserCode(),
                ipAddress, "{\"roles\":" + roles.size() + "}");

        return new AuthDtos.AuthResponse(
                access.token(),
                rawRefresh,
                "Bearer",
                access.expiresAt(),
                new AuthDtos.UserSessionInfo(user.getId(), user.getUserCode(), user.getEmail(),
                        user.getFullName(), roles, user.isMustChangePassword(), access.expiresAt())
        );
    }

    @Transactional(noRollbackFor = AppExceptions.UnauthorizedException.class)
    public AuthDtos.AuthResponse refresh(String rawRefreshToken, String ipAddress) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new AppExceptions.UnauthorizedException("Refresh token is required.");
        }
        String hash = sha256(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new AppExceptions.UnauthorizedException("Invalid refresh token."));

        if (existing.isRevoked()) {
            // Reuse of an already rotated/revoked token indicates potential token theft -> revoke entire family
            refreshTokenRepository.revokeFamily(existing.getTokenFamilyId(), "REUSE_DETECTED");
            auditService.recordSecurityEvent(existing.getUserId(), null, "REFRESH_TOKEN_REUSE", "CRITICAL",
                    "/api/v1/auth/refresh", "POST", 401, ipAddress, "BLOCKED",
                    "Detected reuse of revoked refresh token; entire token family revoked.");
            throw new AppExceptions.UnauthorizedException("Refresh token reuse detected. Session revoked.");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            existing.setRevokedReason("EXPIRED");
            refreshTokenRepository.save(existing);
            throw new AppExceptions.UnauthorizedException("Refresh token has expired.");
        }

        User user = userRepository.findById(existing.getUserId())
                .filter(User::isActive)
                .orElseThrow(() -> new AppExceptions.UnauthorizedException("User account is unavailable."));

        existing.setRevoked(true);
        existing.setRevokedReason("ROTATED");
        existing.setReplacedByAt(Instant.now());
        refreshTokenRepository.save(existing);

        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        JwtService.IssuedToken access = jwtService.issueAccessToken(user.getId(), user.getUserCode(), user.getEmail(), roles);
        String newRawRefresh = createRefreshToken(user.getId(), existing.getTokenFamilyId());

        return new AuthDtos.AuthResponse(
                access.token(),
                newRawRefresh,
                "Bearer",
                access.expiresAt(),
                new AuthDtos.UserSessionInfo(user.getId(), user.getUserCode(), user.getEmail(),
                        user.getFullName(), roles, user.isMustChangePassword(), access.expiresAt())
        );
    }

    @Transactional
    public void logout(AuthenticatedUser principal, String rawRefreshToken, String ipAddress) {
        if (principal != null) {
            tokenBlacklistService.revoke(principal.getJti(), principal.getTokenExpiresAt());
            refreshTokenRepository.revokeAllForUser(principal.getId(), "LOGOUT");
            auditService.recordAudit(principal.getId(), principal.getUserCode(), "USER_LOGOUT",
                    "USER", principal.getUserCode(), ipAddress, "{}");
        } else if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository.findByTokenHash(sha256(rawRefreshToken)).ifPresent(rt -> {
                rt.setRevoked(true);
                rt.setRevokedReason("LOGOUT");
                refreshTokenRepository.save(rt);
            });
        }
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserSessionInfo getCurrentSession(AuthenticatedUser principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found."));
        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        return new AuthDtos.UserSessionInfo(user.getId(), user.getUserCode(), user.getEmail(),
                user.getFullName(), roles, user.isMustChangePassword(), principal.getTokenExpiresAt());
    }

    @Transactional
    public void changePassword(AuthenticatedUser principal, AuthDtos.ChangePasswordRequest req, String ipAddress) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found."));

        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            auditService.recordSecurityEvent(user.getId(), user.getUserCode(), "PASSWORD_CHANGE_FAILED", "MEDIUM",
                    "/api/v1/auth/change-password", "POST", 400, ipAddress, "BLOCKED", "Current password mismatch");
            throw new AppExceptions.BadRequestException("Current password is incorrect.");
        }

        validatePasswordStrength(req.newPassword());
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);

        refreshTokenRepository.revokeAllForUser(user.getId(), "PASSWORD_CHANGED");
        auditService.recordAudit(user.getId(), user.getUserCode(), "PASSWORD_CHANGED",
                "USER", user.getUserCode(), ipAddress, "{\"refreshTokensRevoked\":true}");
    }

    @Transactional
    public void requestPasswordReset(AuthDtos.ForgotPasswordRequest req, String ipAddress) {
        userRepository.findByEmailIgnoreCase(req.email().trim()).ifPresent(u ->
                auditService.recordAudit(u.getId(), u.getUserCode(), "PASSWORD_RESET_REQUESTED",
                        "USER", u.getUserCode(), ipAddress, "{\"channel\":\"DEMO_SAFE_FLOW\"}")
        );
    }

    private String createRefreshToken(UUID userId, UUID familyId) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken rt = new RefreshToken();
        rt.setUserId(userId);
        rt.setTokenHash(sha256(raw));
        rt.setTokenFamilyId(familyId);
        rt.setExpiresAt(Instant.now().plusSeconds(properties.jwt().refreshExpirationSeconds()));
        refreshTokenRepository.save(rt);
        return raw;
    }

    private void recordAttempt(String email, UUID userId, boolean success, String reason, String ip, String ua) {
        LoginAttempt la = new LoginAttempt();
        la.setEmail(email);
        la.setUserId(userId);
        la.setSuccess(success);
        la.setFailureReason(reason);
        la.setIpAddress(ip);
        la.setUserAgent(ua != null && ua.length() > 250 ? ua.substring(0, 250) : ua);
        la.setCorrelationId(MDC.get("correlationId"));
        loginAttemptRepository.save(la);
    }

    private void validatePasswordStrength(String pwd) {
        boolean hasUpper = pwd.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = pwd.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = pwd.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = pwd.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch));
        if (!(hasUpper && hasLower && hasDigit && hasSpecial)) {
            throw new AppExceptions.BadRequestException(
                    "Password must include uppercase, lowercase, numeric, and special characters.");
        }
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
