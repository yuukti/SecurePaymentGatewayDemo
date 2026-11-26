package com.securepay.lab.user;

import com.securepay.lab.audit.AuditService;
import com.securepay.lab.audit.SecurityEvent;
import com.securepay.lab.auth.RefreshTokenRepository;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.security.AuthenticatedUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
public class UserService {

    private static final Set<String> PRIVILEGED_FIELDS = Set.of("role", "roles", "userCode", "customerId", "id", "active", "isAdmin");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public UserDtos.UserResponse getOwnProfile(AuthenticatedUser principal) {
        User u = userRepository.findById(principal.getId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found."));
        return UserDtos.UserResponse.from(u);
    }

    @Transactional(readOnly = true)
    public UserDtos.UserResponse getByUserCode(AuthenticatedUser principal, String userCode, String ip) {
        if (!principal.isAdmin() && !principal.getUserCode().equalsIgnoreCase(userCode)) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "IDOR_ATTEMPT", "HIGH",
                    "/api/v1/customers/" + userCode, "GET", 403, ip, "BLOCKED",
                    "Customer " + principal.getUserCode() + " attempted to access profile of " + userCode
            );
            throw new AppExceptions.ForbiddenAccessException(
                    "Access denied: customers may only view their own profile.", ev.getEventReference());
        }
        User u = userRepository.findByUserCode(userCode)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Customer not found: " + userCode));
        return UserDtos.UserResponse.from(u);
    }

    @Transactional
    public UserDtos.UserResponse updateOwnProfile(AuthenticatedUser principal, UserDtos.UpdateProfileRequest req, String ip) {
        if (!req.getUnexpectedFields().isEmpty()) {
            boolean attemptedPrivilege = req.getUnexpectedFields().keySet().stream()
                    .anyMatch(k -> PRIVILEGED_FIELDS.contains(k));
            String eventType = attemptedPrivilege ? "PRIVILEGE_ESCALATION" : "MASS_ASSIGNMENT_ATTEMPT";
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), eventType, "HIGH",
                    "/api/v1/customers/me", "PUT", 403, ip, "BLOCKED",
                    "Rejected disallowed profile update fields: " + req.getUnexpectedFields().keySet()
            );
            throw new AppExceptions.ForbiddenAccessException(
                    "Disallowed fields cannot be modified via profile update: " + req.getUnexpectedFields().keySet(),
                    ev.getEventReference()
            );
        }

        User u = userRepository.findById(principal.getId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found."));
        u.setFullName(req.getFullName().trim());
        u.setPhone(req.getPhone() != null ? req.getPhone().trim() : null);
        u.setAddress(req.getAddress() != null ? req.getAddress().trim() : null);
        User saved = userRepository.save(u);

        auditService.recordAudit(principal.getId(), principal.getUserCode(), "PROFILE_UPDATED",
                "USER", saved.getUserCode(), ip, "{}");
        return UserDtos.UserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<UserDtos.UserResponse> listUsers(Pageable pageable) {
        return userRepository.findAllByOrderByCreatedAtDesc(pageable).map(UserDtos.UserResponse::from);
    }

    @Transactional
    public UserDtos.UserResponse adminCreateUser(AuthenticatedUser admin, UserDtos.AdminCreateUserRequest req, String ip) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AppExceptions.ConflictException("Email already registered: " + email);
        }
        String roleName = req.role().trim().toUpperCase();
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new AppExceptions.BadRequestException("Unsupported role: " + roleName));

        String prefix = "ADMIN".equals(roleName) ? "ADMIN-" : "CUST-";
        String userCode = prefix + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        User u = new User();
        u.setUserCode(userCode);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setFullName(req.fullName().trim());
        u.setPhone(req.phone());
        u.setAddress(req.address());
        u.setActive(true);
        u.setMustChangePassword(true);
        u.setRoles(Set.of(role));
        User saved = userRepository.save(u);

        auditService.recordAudit(admin.getId(), admin.getUserCode(), "ADMIN_CREATE_USER",
                "USER", saved.getUserCode(), ip, "{\"role\":\"" + roleName + "\"}");
        return UserDtos.UserResponse.from(saved);
    }

    @Transactional
    public UserDtos.UserResponse setUserActive(AuthenticatedUser admin, UUID userId, boolean active, String ip) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found."));
        if (u.getId().equals(admin.getId()) && !active) {
            throw new AppExceptions.BadRequestException("Administrators cannot deactivate their own account.");
        }
        u.setActive(active);
        User saved = userRepository.save(u);
        if (!active) {
            refreshTokenRepository.revokeAllForUser(u.getId(), "ACCOUNT_DEACTIVATED");
        }
        auditService.recordAudit(admin.getId(), admin.getUserCode(),
                active ? "ADMIN_ACTIVATE_USER" : "ADMIN_DEACTIVATE_USER",
                "USER", saved.getUserCode(), ip, "{}");
        return UserDtos.UserResponse.from(saved);
    }

    @Transactional
    public UserDtos.UserResponse unlockUser(AuthenticatedUser admin, UUID userId, String ip) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found."));
        u.setFailedLoginAttempts(0);
        u.setLockedUntil(null);
        User saved = userRepository.save(u);
        auditService.recordAudit(admin.getId(), admin.getUserCode(), "ADMIN_UNLOCK_USER",
                "USER", saved.getUserCode(), ip, "{}");
        return UserDtos.UserResponse.from(saved);
    }
}
