package com.securepay.lab.user;

import com.securepay.lab.audit.SecurityEventRepository;
import com.securepay.lab.auth.LoginAttemptRepository;
import com.securepay.lab.order.OrderRepository;
import com.securepay.lab.payment.PaymentRepository;
import com.securepay.lab.product.ProductRepository;
import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administrator APIs", description = "Admin dashboard KPIs and user lifecycle management (ADMIN role required)")
public class AdminUserController {

    private final UserService userService;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final SecurityEventRepository securityEventRepository;
    private final LoginAttemptRepository loginAttemptRepository;

    public AdminUserController(UserService userService,
                               UserRepository userRepository,
                               ProductRepository productRepository,
                               OrderRepository orderRepository,
                               PaymentRepository paymentRepository,
                               SecurityEventRepository securityEventRepository,
                               LoginAttemptRepository loginAttemptRepository) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.securityEventRepository = securityEventRepository;
        this.loginAttemptRepository = loginAttemptRepository;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Administrator platform and security KPI dashboard")
    public Map<String, Object> getDashboard() {
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalCustomers", userRepository.countCustomers());
        metrics.put("totalProducts", productRepository.count());
        metrics.put("totalOrders", orderRepository.count());
        metrics.put("totalPayments", paymentRepository.count());
        metrics.put("successfulPayments", paymentRepository.countByStatus("SUCCESS"));
        metrics.put("failedPayments", paymentRepository.countByStatus("FAILED"));
        metrics.put("pendingPayments", paymentRepository.countByStatus("PENDING"));
        metrics.put("reconciledPayments", paymentRepository.countByReconciledTrue());
        metrics.put("totalSecurityEvents", securityEventRepository.count());
        metrics.put("blockedAttacks", securityEventRepository.countByDetectionResult("BLOCKED"));
        metrics.put("failedLogins", loginAttemptRepository.countBySuccess(false));
        metrics.put("jwtValidationFailures", securityEventRepository.countByEventType("JWT_INVALID"));
        metrics.put("paymentTamperingAttempts", securityEventRepository.countByEventTypeIn(
                List.of("PAYMENT_TAMPERING", "STATUS_MANIPULATION", "REPLAY_DETECTED")));
        metrics.put("unauthorizedAccessAttempts", securityEventRepository.countByEventTypeIn(
                List.of("PRIVILEGE_ESCALATION", "IDOR_ATTEMPT", "IDENTITY_MANIPULATION")));
        metrics.put("recentLoginAttempts", loginAttemptRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 10)).getContent());
        metrics.put("recentSecurityEvents", securityEventRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 10)).getContent());
        return metrics;
    }

    @GetMapping("/users")
    @Operation(summary = "List all registered users (paginated)")
    public Page<UserDtos.UserResponse> listUsers(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "25") int size) {
        return userService.listUsers(PageRequest.of(page, Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new customer or administrator user")
    public UserDtos.UserResponse createUser(@AuthenticationPrincipal AuthenticatedUser admin,
                                            @Valid @RequestBody UserDtos.AdminCreateUserRequest req,
                                            HttpServletRequest httpReq) {
        return userService.adminCreateUser(admin, req, httpReq.getRemoteAddr());
    }

    @PatchMapping("/users/{id}/status")
    @Operation(summary = "Activate or deactivate a user account")
    public UserDtos.UserResponse updateStatus(@AuthenticationPrincipal AuthenticatedUser admin,
                                              @PathVariable UUID id,
                                              @RequestBody UserDtos.UpdateUserStatusRequest req,
                                              HttpServletRequest httpReq) {
        return userService.setUserActive(admin, id, req.active(), httpReq.getRemoteAddr());
    }

    @PostMapping("/users/{id}/unlock")
    @Operation(summary = "Unlock a locked user account")
    public UserDtos.UserResponse unlockUser(@AuthenticationPrincipal AuthenticatedUser admin,
                                            @PathVariable UUID id,
                                            HttpServletRequest httpReq) {
        return userService.unlockUser(admin, id, httpReq.getRemoteAddr());
    }
}
