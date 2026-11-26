package com.securepay.lab.user;

import com.securepay.lab.audit.SecurityEventRepository;
import com.securepay.lab.order.OrderRepository;
import com.securepay.lab.payment.PaymentRepository;
import com.securepay.lab.product.ProductRepository;
import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Customer APIs", description = "Self-service customer profile and dashboard with strict BOLA/ownership protection")
public class CustomerController {

    private final UserService userService;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final SecurityEventRepository securityEventRepository;

    public CustomerController(UserService userService,
                              ProductRepository productRepository,
                              OrderRepository orderRepository,
                              PaymentRepository paymentRepository,
                              SecurityEventRepository securityEventRepository) {
        this.userService = userService;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.securityEventRepository = securityEventRepository;
    }

    @GetMapping("/me")
    @Operation(summary = "Get authenticated customer's own profile")
    public UserDtos.UserResponse getMyProfile(@AuthenticationPrincipal AuthenticatedUser principal) {
        return userService.getOwnProfile(principal);
    }

    @PutMapping("/me")
    @Operation(summary = "Update allowed profile fields; rejects role/customerId mass assignment")
    public UserDtos.UserResponse updateMyProfile(@AuthenticationPrincipal AuthenticatedUser principal,
                                                 @Valid @RequestBody UserDtos.UpdateProfileRequest req,
                                                 HttpServletRequest httpReq) {
        return userService.updateOwnProfile(principal, req, httpReq.getRemoteAddr());
    }

    @GetMapping("/{userCode}")
    @Operation(summary = "Get customer by userCode (self only for CUSTOMER; cross-customer lookup returns 403 IDOR)")
    public UserDtos.UserResponse getCustomerByCode(@AuthenticationPrincipal AuthenticatedUser principal,
                                                   @PathVariable String userCode,
                                                   HttpServletRequest httpReq) {
        return userService.getByUserCode(principal, userCode, httpReq.getRemoteAddr());
    }

    @GetMapping("/me/dashboard")
    @Operation(summary = "Aggregated customer dashboard metrics for authenticated principal only")
    public Map<String, Object> getCustomerDashboard(@AuthenticationPrincipal AuthenticatedUser principal) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("profile", userService.getOwnProfile(principal));
        res.put("availableProductsCount", productRepository.countByActiveTrue());
        res.put("totalOrders", orderRepository.countByCustomerId(principal.getId()));
        res.put("pendingPayments", paymentRepository.countByCustomerIdAndStatus(principal.getId(), "PENDING"));
        res.put("successfulPayments", paymentRepository.countByCustomerIdAndStatus(principal.getId(), "SUCCESS"));
        res.put("failedPayments", paymentRepository.countByCustomerIdAndStatus(principal.getId(), "FAILED"));
        res.put("recentSecurityNotifications",
                securityEventRepository.findByUserIdOrderByCreatedAtDesc(principal.getId(), PageRequest.of(0, 10)).getContent());
        return res;
    }
}
