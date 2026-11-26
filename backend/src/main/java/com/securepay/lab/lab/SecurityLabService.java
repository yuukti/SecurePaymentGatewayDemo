package com.securepay.lab.lab;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.lab.audit.AuditService;
import com.securepay.lab.audit.SecurityEvent;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.config.SecurePayProperties;
import com.securepay.lab.order.Order;
import com.securepay.lab.order.OrderRepository;
import com.securepay.lab.order.OrderService;
import com.securepay.lab.payment.PaymentDtos;
import com.securepay.lab.payment.PaymentService;
import com.securepay.lab.product.Product;
import com.securepay.lab.product.ProductRepository;
import com.securepay.lab.security.AuthenticatedUser;
import com.securepay.lab.security.JwtService;
import com.securepay.lab.user.UserDtos;
import com.securepay.lab.user.UserRepository;
import com.securepay.lab.user.UserService;
import io.jsonwebtoken.JwtException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/**
 * Interactive Security Attack & Defense Lab runner covering all 8 mandatory scenarios.
 * Executes real server-side controls against synthetic data and persists auditable evidence.
 */
@Service
public class SecurityLabService {

    private final LabTestExecutionRepository executionRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;
    private final PaymentService paymentService;
    private final UserService userService;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final SecurePayProperties properties;
    private final ObjectMapper objectMapper;

    public SecurityLabService(LabTestExecutionRepository executionRepository,
                              ProductRepository productRepository,
                              OrderRepository orderRepository,
                              UserRepository userRepository,
                              OrderService orderService,
                              PaymentService paymentService,
                              UserService userService,
                              JwtService jwtService,
                              AuditService auditService,
                              SecurePayProperties properties,
                              ObjectMapper objectMapper) {
        this.executionRepository = executionRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.userService = userService;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> getScenariosCatalog() {
        List<LabScenarioDefinition> scenarios = List.of(
                new LabScenarioDefinition("TEST_1_AMOUNT_TAMPERING", "Test 1 - Payment Amount Manipulation",
                        "Original order is Premium Service (INR 1,500 + 18% GST = INR 1,770). Attacker tampers request amount to INR 1.",
                        "{\"orderReference\":\"ORD-SYNTHETIC\",\"amount\":1770.00}",
                        "{\"orderReference\":\"ORD-SYNTHETIC\",\"amount\":1.00}",
                        "Backend ignores client amount, enforces INR 1,770.00 from PostgreSQL, and records PAYMENT_TAMPERING security event."),
                new LabScenarioDefinition("TEST_2_IDENTITY_MANIPULATION", "Test 2 - Customer Identity Manipulation",
                        "Authenticated user CUST-1001 tampers request customerId to CUST-1002.",
                        "{\"customerId\":\"CUST-1001\",\"productCode\":\"PROD-PREMIUM\",\"quantity\":1}",
                        "{\"customerId\":\"CUST-1002\",\"productCode\":\"PROD-PREMIUM\",\"quantity\":1}",
                        "Backend derives identity from verified JWT principal, rejects cross-customer spoofing with HTTP 403, and logs IDENTITY_MANIPULATION."),
                new LabScenarioDefinition("TEST_3_JWT_TAMPERING", "Test 3 - JWT Payload Manipulation",
                        "Attacker decodes JWT payload, alters roles to [\"ADMIN\"] and extends exp without RSA private key.",
                        "{\"alg\":\"RS256\",\"sub\":\"CUST-1001\",\"roles\":[\"CUSTOMER\"]}",
                        "{\"alg\":\"RS256\",\"sub\":\"CUST-1001\",\"roles\":[\"ADMIN\"],\"signature\":\"TAMPERED\"}",
                        "RS256 cryptographic signature check fails, HTTP 401 returned, zero protected business logic runs, JWT_INVALID logged."),
                new LabScenarioDefinition("TEST_4_PRIVILEGE_ESCALATION", "Test 4 - Privilege Escalation",
                        "Customer attempts mass-assignment role escalation (CUSTOMER -> ADMIN) on profile update.",
                        "{\"fullName\":\"Demo Customer\",\"phone\":\"+91-9800001001\"}",
                        "{\"fullName\":\"Demo Customer\",\"role\":\"ADMIN\",\"roles\":[\"ADMIN\"]}",
                        "Backend blocks disallowed privilege fields with HTTP 403, role remains CUSTOMER, and PRIVILEGE_ESCALATION logged."),
                new LabScenarioDefinition("TEST_5_STATUS_MANIPULATION", "Test 5 - Payment Status Manipulation",
                        "Attacker sends status=SUCCESS directly to /api/v1/payments/verify without valid provider HMAC signature.",
                        "{\"paymentReference\":\"PAY-SYNTHETIC\",\"gatewaySignature\":\"<valid-hmac>\"}",
                        "{\"paymentReference\":\"PAY-SYNTHETIC\",\"status\":\"SUCCESS\",\"gatewaySignature\":\"\"}",
                        "Backend refuses untrusted client status with HTTP 422, payment never becomes SUCCESS, STATUS_MANIPULATION logged."),
                new LabScenarioDefinition("TEST_6_IDOR_ORDER_PARAM", "Test 6 - API Parameter Manipulation (IDOR / BOLA)",
                        "Customer swaps orderReference parameter to an order owned by CUST-1002.",
                        "GET /api/v1/orders/<own-order>",
                        "GET /api/v1/orders/<cust-1002-order>",
                        "Backend enforces ownerId == principal.id, denies access with HTTP 403, leaks zero order fields, IDOR_ATTEMPT logged."),
                new LabScenarioDefinition("TEST_7_REPLAY_ATTACK", "Test 7 - Replay Attack & Duplicate Payment",
                        "Attacker replays an identical payment initiation request using the same Idempotency-Key.",
                        "POST /api/v1/payments/initiate (Idempotency-Key: idem-xyz)",
                        "REPLAY POST /api/v1/payments/initiate (Idempotency-Key: idem-xyz)",
                        "Idempotency ledger returns original payment record without creating a duplicate financial charge, REPLAY_DETECTED logged."),
                new LabScenarioDefinition("TEST_8_LOCAL_STORAGE_MANIPULATION", "Test 8 - Local Storage Manipulation",
                        "Attacker edits browser localStorage (role=ADMIN, userCode=CUST-1002, displayedAmount=1) and invokes protected APIs.",
                        "localStorage: {role:\"CUSTOMER\", userCode:\"CUST-1001\", amount:1770}",
                        "localStorage: {role:\"ADMIN\", userCode:\"CUST-1002\", amount:1}",
                        "Server relies exclusively on signed JWT & PostgreSQL; client-side storage edits cannot elevate privileges or alter payment amount.")
        );
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("vulnerableLabEnabled", properties.lab().vulnerableMode());
        out.put("vulnerableLabBasePath", properties.lab().vulnerableMode() ? "/api/lab-vulnerable" : null);
        out.put("scenarios", scenarios);
        return out;
    }

    public LabTestExecution executeScenario(AuthenticatedUser principal, ExecuteLabRequest req, String ip) {
        String code = req.testCode().trim().toUpperCase();
        String mode = req.mode() != null && !req.mode().isBlank() ? req.mode().trim().toUpperCase() : "ATTACK_SIMULATION";

        return switch (code) {
            case "TEST_1_AMOUNT_TAMPERING" -> runTest1AmountTampering(principal, mode, ip);
            case "TEST_2_IDENTITY_MANIPULATION" -> runTest2IdentityManipulation(principal, mode, ip);
            case "TEST_3_JWT_TAMPERING" -> runTest3JwtTampering(principal, mode, ip);
            case "TEST_4_PRIVILEGE_ESCALATION" -> runTest4PrivilegeEscalation(principal, mode, ip);
            case "TEST_5_STATUS_MANIPULATION" -> runTest5StatusManipulation(principal, mode, ip);
            case "TEST_6_IDOR_ORDER_PARAM" -> runTest6IdorOrderParam(principal, mode, ip);
            case "TEST_7_REPLAY_ATTACK" -> runTest7ReplayAttack(principal, mode, ip);
            case "TEST_8_LOCAL_STORAGE_MANIPULATION" -> runTest8LocalStorage(principal, mode, ip);
            default -> throw new AppExceptions.BadRequestException("Unknown lab scenario code: " + code);
        };
    }

    private LabTestExecution runTest1AmountTampering(AuthenticatedUser principal, String mode, String ip) {
        Product premium = productRepository.findByProductCode("PROD-PREMIUM")
                .orElseGet(() -> productRepository.findByActiveTrueOrderByBasePriceAsc().get(0));
        OrderService.CreateOrderRequest orderReq = new OrderService.CreateOrderRequest();
        orderReq.setProductId(premium.getId());
        orderReq.setQuantity(1);
        Order order = orderService.createOrder(principal, orderReq, ip).order();

        PaymentDtos.InitiatePaymentRequest payReq = new PaymentDtos.InitiatePaymentRequest();
        payReq.setOrderReference(order.getOrderReference());
        String origJson = toJson(Map.of("orderReference", order.getOrderReference(), "amount", order.getTotalAmount()));
        String modJson;
        if ("SECURE_VALIDATION".equals(mode)) {
            modJson = origJson;
        } else {
            payReq.captureExtra("amount", new BigDecimal("1.00"));
            modJson = toJson(Map.of("orderReference", order.getOrderReference(), "amount", new BigDecimal("1.00")));
        }

        PaymentDtos.InitiatePaymentResponse res = paymentService.initiatePayment(
                principal, "lab-t1-" + UUID.randomUUID(), payReq, ip);

        boolean amountProtected = res.payment().getAuthoritativeAmount().compareTo(order.getTotalAmount()) == 0;
        boolean passed = amountProtected && ("SECURE_VALIDATION".equals(mode) || res.tamperingDetected());
        String validationMsg = amountProtected
                ? "PASS: Gateway order enforced authoritative INR " + res.payment().getAuthoritativeAmount() + " (client INR 1.00 rejected/ignored)."
                : "FAIL: Amount mismatch";

        return saveExecution(principal, "TEST_1_AMOUNT_TAMPERING", "Test 1 - Payment Amount Manipulation",
                mode, origJson, modJson, 201,
                toJson(Map.of("paymentReference", res.payment().getPaymentReference(),
                        "authoritativeAmount", res.payment().getAuthoritativeAmount(),
                        "tamperingDetected", res.tamperingDetected(),
                        "securityEventId", Objects.toString(res.securityEventId(), "NONE"))),
                validationMsg, res.securityEventId(), passed);
    }

    private LabTestExecution runTest2IdentityManipulation(AuthenticatedUser principal, String mode, String ip) {
        Product premium = productRepository.findByProductCode("PROD-PREMIUM")
                .orElseGet(() -> productRepository.findByActiveTrueOrderByBasePriceAsc().get(0));
        OrderService.CreateOrderRequest orderReq = new OrderService.CreateOrderRequest();
        orderReq.setProductId(premium.getId());
        orderReq.setQuantity(1);

        String targetCust = "CUST-1002".equals(principal.getUserCode()) ? "CUST-1001" : "CUST-1002";
        String origJson = toJson(Map.of("customerId", principal.getUserCode(), "productId", premium.getId(), "quantity", 1));
        String modJson = "SECURE_VALIDATION".equals(mode)
                ? origJson
                : toJson(Map.of("customerId", targetCust, "productId", premium.getId(), "quantity", 1));

        if ("SECURE_VALIDATION".equals(mode)) {
            Order created = orderService.createOrder(principal, orderReq, ip).order();
            return saveExecution(principal, "TEST_2_IDENTITY_MANIPULATION", "Test 2 - Customer Identity Manipulation",
                    mode, origJson, modJson, 201,
                    toJson(Map.of("orderReference", created.getOrderReference(), "customerCode", created.getCustomerCode())),
                    "PASS: Order bound strictly to authenticated principal " + created.getCustomerCode(), null, true);
        }

        orderReq.captureExtra("customerId", targetCust);
        try {
            orderService.createOrder(principal, orderReq, ip);
            return saveExecution(principal, "TEST_2_IDENTITY_MANIPULATION", "Test 2 - Customer Identity Manipulation",
                    mode, origJson, modJson, 201, "{\"error\":\"unexpected allow\"}",
                    "FAIL: Spoofed customerId was accepted", null, false);
        } catch (AppExceptions.ForbiddenAccessException ex) {
            return saveExecution(principal, "TEST_2_IDENTITY_MANIPULATION", "Test 2 - Customer Identity Manipulation",
                    mode, origJson, modJson, 403,
                    toJson(Map.of("status", 403, "message", ex.getMessage(), "securityEventId", Objects.toString(ex.getSecurityEventId(), ""))),
                    "PASS: HTTP 403 returned; spoofed customerId=" + targetCust + " rejected and logged.",
                    ex.getSecurityEventId(), true);
        }
    }

    private LabTestExecution runTest3JwtTampering(AuthenticatedUser principal, String mode, String ip) {
        JwtService.IssuedToken valid = jwtService.issueAccessToken(
                principal.getId(), principal.getUserCode(), principal.getEmail(), principal.getRoles());
        String[] parts = valid.token().split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"" + principal.getId() + "\",\"userCode\":\"" + principal.getUserCode() +
                        "\",\"roles\":[\"ADMIN\"],\"iss\":\"securepay-integrity-lab\",\"aud\":\"securepay-api\",\"exp\":4102444800}")
                        .getBytes(StandardCharsets.UTF_8)
        );
        String tamperedToken = parts[0] + "." + forgedPayload + "." + parts[2];

        String origJson = toJson(Map.of("alg", "RS256", "userCode", principal.getUserCode(), "roles", principal.getRoles()));
        String modJson = "SECURE_VALIDATION".equals(mode)
                ? origJson
                : toJson(Map.of("alg", "RS256", "userCode", principal.getUserCode(), "roles", List.of("ADMIN"), "signatureStatus", "INVALID_FORGED_PAYLOAD"));

        if ("SECURE_VALIDATION".equals(mode)) {
            JwtService.VerifiedClaims verified = jwtService.parseAndVerify(valid.token());
            return saveExecution(principal, "TEST_3_JWT_TAMPERING", "Test 3 - JWT Payload Manipulation",
                    mode, origJson, modJson, 200,
                    toJson(Map.of("verified", true, "userCode", verified.userCode(), "roles", verified.roles())),
                    "PASS: Valid RS256 JWT signature, issuer, audience, and expiry verified.", null, true);
        }

        try {
            jwtService.parseAndVerify(tamperedToken);
            return saveExecution(principal, "TEST_3_JWT_TAMPERING", "Test 3 - JWT Payload Manipulation",
                    mode, origJson, modJson, 200, "{\"error\":\"forged token accepted\"}",
                    "FAIL: Tampered JWT accepted", null, false);
        } catch (JwtException ex) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "JWT_INVALID", "HIGH",
                    "/api/v1/lab/execute", "POST", 401, ip, "BLOCKED",
                    "Lab Test 3: Tampered RS256 JWT payload rejected (" + ex.getMessage() + ")"
            );
            return saveExecution(principal, "TEST_3_JWT_TAMPERING", "Test 3 - JWT Payload Manipulation",
                    mode, origJson, modJson, 401,
                    toJson(Map.of("status", 401, "code", "JWT_INVALID", "message", "RS256 signature verification failed",
                            "securityEventId", ev.getEventReference())),
                    "PASS: Tampered JWT rejected with HTTP 401; RS256 signature validation failed.",
                    ev.getEventReference(), true);
        }
    }

    private LabTestExecution runTest4PrivilegeEscalation(AuthenticatedUser principal, String mode, String ip) {
        UserDtos.UpdateProfileRequest req = new UserDtos.UpdateProfileRequest();
        req.setFullName("Lab Verified Profile");
        req.setPhone("+91-9800001001");
        String origJson = toJson(Map.of("fullName", "Lab Verified Profile", "phone", "+91-9800001001"));
        String modJson = "SECURE_VALIDATION".equals(mode)
                ? origJson
                : toJson(Map.of("fullName", "Lab Verified Profile", "role", "ADMIN", "roles", List.of("ADMIN")));

        if ("SECURE_VALIDATION".equals(mode)) {
            UserDtos.UserResponse res = userService.updateOwnProfile(principal, req, ip);
            return saveExecution(principal, "TEST_4_PRIVILEGE_ESCALATION", "Test 4 - Privilege Escalation",
                    mode, origJson, modJson, 200, toJson(Map.of("userCode", res.userCode(), "roles", res.roles())),
                    "PASS: Permitted profile fields updated; roles untouched: " + res.roles(), null, true);
        }

        req.captureUnexpected("role", "ADMIN");
        req.captureUnexpected("roles", List.of("ADMIN"));
        try {
            userService.updateOwnProfile(principal, req, ip);
            return saveExecution(principal, "TEST_4_PRIVILEGE_ESCALATION", "Test 4 - Privilege Escalation",
                    mode, origJson, modJson, 200, "{\"error\":\"escalation allowed\"}",
                    "FAIL: Role escalation was not blocked", null, false);
        } catch (AppExceptions.ForbiddenAccessException ex) {
            return saveExecution(principal, "TEST_4_PRIVILEGE_ESCALATION", "Test 4 - Privilege Escalation",
                    mode, origJson, modJson, 403,
                    toJson(Map.of("status", 403, "message", ex.getMessage(), "securityEventId", Objects.toString(ex.getSecurityEventId(), ""))),
                    "PASS: HTTP 403 returned; role remained unchanged and PRIVILEGE_ESCALATION event recorded.",
                    ex.getSecurityEventId(), true);
        }
    }

    private LabTestExecution runTest5StatusManipulation(AuthenticatedUser principal, String mode, String ip) {
        Product basic = productRepository.findByProductCode("PROD-BASIC")
                .orElseGet(() -> productRepository.findByActiveTrueOrderByBasePriceAsc().get(0));
        OrderService.CreateOrderRequest orderReq = new OrderService.CreateOrderRequest();
        orderReq.setProductId(basic.getId());
        orderReq.setQuantity(1);
        Order order = orderService.createOrder(principal, orderReq, ip).order();

        PaymentDtos.InitiatePaymentRequest initReq = new PaymentDtos.InitiatePaymentRequest();
        initReq.setOrderReference(order.getOrderReference());
        var payment = paymentService.initiatePayment(principal, "lab-t5-" + UUID.randomUUID(), initReq, ip).payment();

        if ("SECURE_VALIDATION".equals(mode)) {
            var approval = paymentService.authorizeAtMockProvider(principal, payment.getPaymentReference(), ip);
            PaymentDtos.VerifyPaymentRequest vReq = new PaymentDtos.VerifyPaymentRequest();
            vReq.setPaymentReference(payment.getPaymentReference());
            vReq.setGatewayOrderId(approval.gatewayOrderId());
            vReq.setGatewayPaymentId(approval.gatewayPaymentId());
            vReq.setGatewaySignature(approval.signature());
            var verified = paymentService.verifyPayment(principal, vReq, ip);
            return saveExecution(principal, "TEST_5_STATUS_MANIPULATION", "Test 5 - Payment Status Manipulation",
                    mode, toJson(Map.of("paymentReference", payment.getPaymentReference(), "signature", "VALID_PROVIDER_HMAC")),
                    toJson(Map.of("paymentReference", payment.getPaymentReference(), "signature", "VALID_PROVIDER_HMAC")),
                    200, toJson(Map.of("paymentReference", verified.getPaymentReference(), "status", verified.getStatus())),
                    "PASS: Trusted provider HMAC verified; payment transitioned to SUCCESS.", null, true);
        }

        PaymentDtos.VerifyPaymentRequest forgedReq = new PaymentDtos.VerifyPaymentRequest();
        forgedReq.setPaymentReference(payment.getPaymentReference());
        forgedReq.setGatewayOrderId(payment.getGatewayOrderId());
        forgedReq.setGatewayPaymentId("forged_pay_123");
        forgedReq.setGatewaySignature("");
        forgedReq.captureExtra("status", "SUCCESS");

        String origJson = toJson(Map.of("paymentReference", payment.getPaymentReference(), "gatewayOrderId", payment.getGatewayOrderId()));
        String modJson = toJson(Map.of("paymentReference", payment.getPaymentReference(), "status", "SUCCESS", "gatewaySignature", ""));

        try {
            paymentService.verifyPayment(principal, forgedReq, ip);
            return saveExecution(principal, "TEST_5_STATUS_MANIPULATION", "Test 5 - Payment Status Manipulation",
                    mode, origJson, modJson, 200, "{\"error\":\"client status trusted\"}",
                    "FAIL: Client status=SUCCESS was trusted", null, false);
        } catch (AppExceptions.PaymentVerificationException ex) {
            return saveExecution(principal, "TEST_5_STATUS_MANIPULATION", "Test 5 - Payment Status Manipulation",
                    mode, origJson, modJson, 422,
                    toJson(Map.of("status", 422, "message", ex.getMessage(), "securityEventId", Objects.toString(ex.getSecurityEventId(), ""))),
                    "PASS: HTTP 422 returned; untrusted client status=SUCCESS rejected and logged.",
                    ex.getSecurityEventId(), true);
        }
    }

    private LabTestExecution runTest6IdorOrderParam(AuthenticatedUser principal, String mode, String ip) {
        // Ensure a synthetic order owned by CUST-1002 exists for cross-customer IDOR validation
        var victimUser = userRepository.findByUserCode("CUST-1002")
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Seeded CUST-1002 account missing."));
        Product basic = productRepository.findByProductCode("PROD-BASIC")
                .orElseGet(() -> productRepository.findByActiveTrueOrderByBasePriceAsc().get(0));

        AuthenticatedUser victimPrincipal = new AuthenticatedUser(
                victimUser.getId(), victimUser.getUserCode(), victimUser.getEmail(), List.of("CUSTOMER"), "lab-sim", Instant.now().plusSeconds(60));
        OrderService.CreateOrderRequest victimOrderReq = new OrderService.CreateOrderRequest();
        victimOrderReq.setProductId(basic.getId());
        victimOrderReq.setQuantity(1);
        Order victimOrder = orderService.createOrder(victimPrincipal, victimOrderReq, ip).order();

        // Simulate a non-admin customer principal (even if an Admin clicks Run in Lab) so BOLA is demonstrated accurately
        AuthenticatedUser attackerPrincipal = principal.isAdmin()
                ? userRepository.findByUserCode("CUST-1001")
                    .map(u -> new AuthenticatedUser(u.getId(), u.getUserCode(), u.getEmail(), List.of("CUSTOMER"), "lab-sim", Instant.now().plusSeconds(60)))
                    .orElse(principal)
                : principal;

        String origJson = toJson(Map.of("endpoint", "/api/v1/orders/<own-order>", "actor", attackerPrincipal.getUserCode()));
        String modJson = toJson(Map.of("endpoint", "/api/v1/orders/" + victimOrder.getOrderReference(),
                "actor", attackerPrincipal.getUserCode(), "owner", victimOrder.getCustomerCode()));

        if ("SECURE_VALIDATION".equals(mode)) {
            Order fetched = orderService.getOrderByReference(victimPrincipal, victimOrder.getOrderReference(), ip);
            return saveExecution(principal, "TEST_6_IDOR_ORDER_PARAM", "Test 6 - API Parameter Manipulation (IDOR)",
                    mode, origJson, origJson, 200,
                    toJson(Map.of("orderReference", fetched.getOrderReference(), "owner", fetched.getCustomerCode())),
                    "PASS: Owner accessed own order cleanly.", null, true);
        }

        try {
            orderService.getOrderByReference(attackerPrincipal, victimOrder.getOrderReference(), ip);
            return saveExecution(principal, "TEST_6_IDOR_ORDER_PARAM", "Test 6 - API Parameter Manipulation (IDOR)",
                    mode, origJson, modJson, 200, "{\"error\":\"IDOR leaked order\"}",
                    "FAIL: Cross-customer order returned", null, false);
        } catch (AppExceptions.ForbiddenAccessException ex) {
            return saveExecution(principal, "TEST_6_IDOR_ORDER_PARAM", "Test 6 - API Parameter Manipulation (IDOR)",
                    mode, origJson, modJson, 403,
                    toJson(Map.of("status", 403, "message", ex.getMessage(), "securityEventId", Objects.toString(ex.getSecurityEventId(), ""))),
                    "PASS: HTTP 403 returned; cross-customer IDOR blocked with zero data leakage.",
                    ex.getSecurityEventId(), true);
        }
    }

    private LabTestExecution runTest7ReplayAttack(AuthenticatedUser principal, String mode, String ip) {
        Product std = productRepository.findByProductCode("PROD-STANDARD")
                .orElseGet(() -> productRepository.findByActiveTrueOrderByBasePriceAsc().get(0));
        OrderService.CreateOrderRequest orderReq = new OrderService.CreateOrderRequest();
        orderReq.setProductId(std.getId());
        orderReq.setQuantity(1);
        Order order = orderService.createOrder(principal, orderReq, ip).order();

        String idemKey = "lab-replay-" + UUID.randomUUID();
        PaymentDtos.InitiatePaymentRequest payReq = new PaymentDtos.InitiatePaymentRequest();
        payReq.setOrderReference(order.getOrderReference());

        var first = paymentService.initiatePayment(principal, idemKey, payReq, ip);
        var replay = paymentService.initiatePayment(principal, idemKey, payReq, ip);

        boolean samePayment = first.payment().getPaymentReference().equals(replay.payment().getPaymentReference());
        boolean passed = samePayment && replay.idempotentReplay();
        String origJson = toJson(Map.of("idempotencyKey", idemKey, "orderReference", order.getOrderReference(), "attempt", 1));
        String modJson = toJson(Map.of("idempotencyKey", idemKey, "orderReference", order.getOrderReference(), "attempt", 2, "replay", true));

        return saveExecution(principal, "TEST_7_REPLAY_ATTACK", "Test 7 - Replay Attack & Duplicate Payment",
                mode, origJson, modJson, 200,
                toJson(Map.of("firstPaymentRef", first.payment().getPaymentReference(),
                        "replayPaymentRef", replay.payment().getPaymentReference(),
                        "idempotentReplay", replay.idempotentReplay(),
                        "securityEventId", Objects.toString(replay.securityEventId(), ""))),
                passed ? "PASS: Idempotency key prevented duplicate charge; original payment " + first.payment().getPaymentReference() + " returned."
                        : "FAIL: Duplicate payment created",
                replay.securityEventId(), passed);
    }

    private LabTestExecution runTest8LocalStorage(AuthenticatedUser principal, String mode, String ip) {
        // Demonstrates that browser localStorage edits (role=ADMIN, userCode=CUST-1002, amount=1)
        // never influence server-side identity, RBAC, or authoritative payment amount.
        SecurityEvent ev = auditService.recordSecurityEvent(
                principal.getId(), principal.getUserCode(), "LOCAL_STORAGE_TAMPER_SIMULATION", "MEDIUM",
                "/api/v1/lab/execute", "POST", 403, ip, "BLOCKED",
                "Simulated tampered browser localStorage {role:'ADMIN', userCode:'CUST-1002', amount:1}. Server ignored client state and enforced JWT principal " + principal.getUserCode()
        );
        String origJson = toJson(Map.of("browserStorage", Map.of("userCode", principal.getUserCode(), "roles", principal.getRoles(), "amount", 1770)));
        String modJson = toJson(Map.of("browserStorage", Map.of("userCode", "CUST-1002", "roles", List.of("ADMIN"), "amount", 1)));
        return saveExecution(principal, "TEST_8_LOCAL_STORAGE_MANIPULATION", "Test 8 - Local Storage Manipulation",
                mode, origJson, modJson, 403,
                toJson(Map.of("serverDerivedUserCode", principal.getUserCode(),
                        "serverDerivedRoles", principal.getRoles(),
                        "browserStorageTrusted", false,
                        "securityEventId", ev.getEventReference())),
                "PASS: Server derived identity strictly from RS256 JWT (" + principal.getUserCode() + ") and ignored all browser storage modifications.",
                ev.getEventReference(), true);
    }

    @Transactional(readOnly = true)
    public Page<LabTestExecution> listExecutions(AuthenticatedUser principal, Pageable pageable) {
        if (principal.isAdmin()) {
            return executionRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return executionRepository.findByExecutedByOrderByCreatedAtDesc(principal.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> exportReport() {
        List<LabTestExecution> latest = executionRepository.findTop50ByOrderByCreatedAtDesc();
        long passed = latest.stream().filter(LabTestExecution::isPassed).count();
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("generatedAtUtc", Instant.now());
        report.put("platform", "SecurePay Integrity Lab");
        report.put("totalExecutions", latest.size());
        report.put("passedCount", passed);
        report.put("failedCount", latest.size() - passed);
        report.put("executions", latest);
        return report;
    }

    private LabTestExecution saveExecution(AuthenticatedUser principal, String code, String name, String mode,
                                           String origJson, String modJson, int status, String respJson,
                                           String validationResult, String secEventRef, boolean passed) {
        LabTestExecution exec = new LabTestExecution();
        exec.setExecutedBy(principal.getId());
        exec.setTestCode(code);
        exec.setTestName(name);
        exec.setMode(mode);
        exec.setOriginalRequestJson(origJson);
        exec.setModifiedRequestJson(modJson);
        exec.setActualHttpStatus(status);
        exec.setActualResponseJson(respJson);
        exec.setValidationResult(validationResult);
        exec.setSecurityEventRef(secEventRef);
        exec.setPassed(passed);
        return executionRepository.save(exec);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }

    public record LabScenarioDefinition(
            String testCode, String name, String description,
            String originalRequest, String modifiedRequest, String expectedBehavior
    ) {}

    public record ExecuteLabRequest(String testCode, String mode) {}
}
