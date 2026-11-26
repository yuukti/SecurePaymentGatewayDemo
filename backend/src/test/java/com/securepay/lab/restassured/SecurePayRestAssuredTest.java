package com.securepay.lab.restassured;

import com.securepay.lab.payment.PaymentGatewayProvider;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/**
 * End-to-End HTTP Security & Business Logic REST Assured Suite.
 * Validates AC-06 through AC-18, AC-22, and AC-25 against the live Spring Boot server.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SecurePayRestAssuredTest {

    @LocalServerPort
    private int port;

    @Autowired
    private PaymentGatewayProvider gatewayProvider;

    @BeforeEach
    void setup() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
    }

    private String loginAndGetToken(String email, String password) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", password))
                .when()
                .post("/api/v1/auth/login")
                .then()
                .statusCode(200)
                .body("accessToken", notNullValue())
                .body("tokenType", equalTo("Bearer"))
                .extract()
                .path("accessToken");
    }

    @Test
    @Order(1)
    void adminAndCustomerLoginAndRbacEnforcement() {
        String adminToken = loginAndGetToken("admin@securepay.demo", "Admin@12345");
        String custToken = loginAndGetToken("customer@securepay.demo", "Customer@12345");

        // Admin accesses dashboard
        given().header("Authorization", "Bearer " + adminToken)
                .when().get("/api/v1/admin/dashboard")
                .then().statusCode(200)
                .body("totalProducts", greaterThanOrEqualTo(4));

        // Customer blocked from admin dashboard with 403 + security event
        given().header("Authorization", "Bearer " + custToken)
                .when().get("/api/v1/admin/dashboard")
                .then().statusCode(403)
                .body("securityEventId", notNullValue());
    }

    @Test
    @Order(2)
    void jwtSignatureTamperingIsRejectedWith401() {
        String custToken = loginAndGetToken("customer@securepay.demo", "Customer@12345");
        String[] parts = custToken.split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"00000000-0000-0000-0000-000000000001\",\"roles\":[\"ADMIN\"],\"iss\":\"securepay-integrity-lab\",\"aud\":\"securepay-api\",\"exp\":4102444800}"
                        .getBytes(StandardCharsets.UTF_8)
        );
        String tampered = parts[0] + "." + forgedPayload + "." + parts[2];

        given().header("Authorization", "Bearer " + tampered)
                .when().get("/api/v1/auth/me")
                .then().statusCode(401)
                .body("code", equalTo("JWT_INVALID"))
                .body("securityEventId", notNullValue());
    }

    @Test
    @Order(3)
    void privilegeEscalationAndIdorAreRejectedWith403() {
        String cust1Token = loginAndGetToken("customer@securepay.demo", "Customer@12345");

        // Mass assignment role escalation on profile update
        given().header("Authorization", "Bearer " + cust1Token)
                .contentType(ContentType.JSON)
                .body(Map.of("fullName", "Aarav", "role", "ADMIN", "roles", List.of("ADMIN")))
                .when().put("/api/v1/customers/me")
                .then().statusCode(403)
                .body("securityEventId", notNullValue());

        // Cross-customer profile lookup (IDOR)
        given().header("Authorization", "Bearer " + cust1Token)
                .when().get("/api/v1/customers/CUST-1002")
                .then().statusCode(403)
                .body("securityEventId", notNullValue());

        // Spoofed customerId during order creation
        given().header("Authorization", "Bearer " + cust1Token)
                .contentType(ContentType.JSON)
                .body(Map.of("productId", "22222222-2222-2222-2222-222222222203", "quantity", 1, "customerId", "CUST-1002"))
                .when().post("/api/v1/orders")
                .then().statusCode(403)
                .body("securityEventId", notNullValue());
    }

    @Test
    @Order(4)
    void paymentAmountTamperingStatusBypassReplayAndTrustedVerification() {
        String cust1Token = loginAndGetToken("customer@securepay.demo", "Customer@12345");
        String cust2Token = loginAndGetToken("customer2@securepay.demo", "Customer@12345");

        // Create Premium Service order (INR 1,500 + 18% GST = 1,770) even if client tampers amount=1
        Response orderRes = given().header("Authorization", "Bearer " + cust1Token)
                .contentType(ContentType.JSON)
                .body(Map.of("productId", "22222222-2222-2222-2222-222222222203", "quantity", 1, "amount", 1.00))
                .when().post("/api/v1/orders")
                .then().statusCode(201)
                .body("order.subtotalAmount", equalTo(1500.00f))
                .body("order.gstAmount", equalTo(270.00f))
                .body("order.totalAmount", equalTo(1770.00f))
                .body("tamperingDetected", equalTo(true))
                .extract().response();

        String orderRef = orderRes.path("order.orderReference");

        // IDOR check: CUST-1002 cannot view CUST-1001's order
        given().header("Authorization", "Bearer " + cust2Token)
                .when().get("/api/v1/orders/" + orderRef)
                .then().statusCode(403)
                .body("securityEventId", notNullValue());

        // Initiate payment with tampered amount=1.00 -> backend MUST enforce 1770.00
        String idemKey = "ra-idem-" + UUID.randomUUID();
        Response initRes = given().header("Authorization", "Bearer " + cust1Token)
                .header("Idempotency-Key", idemKey)
                .contentType(ContentType.JSON)
                .body(Map.of("orderReference", orderRef, "amount", 1.00, "status", "SUCCESS"))
                .when().post("/api/v1/payments/initiate")
                .then().statusCode(201)
                .body("payment.authoritativeAmount", equalTo(1770.00f))
                .body("payment.status", equalTo("PENDING"))
                .body("tamperingDetected", equalTo(true))
                .body("securityEventId", notNullValue())
                .extract().response();

        String payRef = initRes.path("payment.paymentReference");
        String gwOrderId = initRes.path("payment.gatewayOrderId");

        // Replay attack with identical Idempotency-Key returns same payment without duplicate
        given().header("Authorization", "Bearer " + cust1Token)
                .header("Idempotency-Key", idemKey)
                .contentType(ContentType.JSON)
                .body(Map.of("orderReference", orderRef))
                .when().post("/api/v1/payments/initiate")
                .then().statusCode(200)
                .body("idempotentReplay", equalTo(true))
                .body("payment.paymentReference", equalTo(payRef));

        // Client attempts to force status=SUCCESS without provider signature -> 422
        given().header("Authorization", "Bearer " + cust1Token)
                .contentType(ContentType.JSON)
                .body(Map.of("paymentReference", payRef, "gatewayOrderId", gwOrderId, "status", "SUCCESS"))
                .when().post("/api/v1/payments/verify")
                .then().statusCode(422)
                .body("securityEventId", notNullValue());

        // Trusted Mock Provider authorization + cryptographic verification -> SUCCESS
        Response authz = given().header("Authorization", "Bearer " + cust1Token)
                .when().post("/api/v1/payments/" + payRef + "/mock-authorize")
                .then().statusCode(200)
                .body("signature", notNullValue())
                .extract().response();

        given().header("Authorization", "Bearer " + cust1Token)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "paymentReference", payRef,
                        "gatewayOrderId", authz.path("gatewayOrderId"),
                        "gatewayPaymentId", authz.path("gatewayPaymentId"),
                        "gatewaySignature", authz.path("signature")
                ))
                .when().post("/api/v1/payments/verify")
                .then().statusCode(200)
                .body("status", equalTo("SUCCESS"))
                .body("authoritativeAmount", equalTo(1770.00f));

        // Receipt available after verified SUCCESS
        given().header("Authorization", "Bearer " + cust1Token)
                .when().get("/api/v1/payments/" + payRef + "/receipt")
                .then().statusCode(200)
                .body("totalAmount", equalTo(1770.00f))
                .body("status", equalTo("SUCCESS"));
    }

    @Test
    @Order(5)
    void webhookRejectsInvalidHmacAndAcceptsValidHmac() {
        String custToken = loginAndGetToken("customer@securepay.demo", "Customer@12345");
        String orderRef = given().header("Authorization", "Bearer " + custToken)
                .contentType(ContentType.JSON)
                .body(Map.of("productId", "22222222-2222-2222-2222-222222222201", "quantity", 1))
                .when().post("/api/v1/orders").then().statusCode(201).extract().path("order.orderReference");

        String gwOrderId = given().header("Authorization", "Bearer " + custToken)
                .header("Idempotency-Key", "wh-test-" + UUID.randomUUID())
                .contentType(ContentType.JSON)
                .body(Map.of("orderReference", orderRef))
                .when().post("/api/v1/payments/initiate").then().statusCode(201).extract().path("payment.gatewayOrderId");

        String payload = "{\"gatewayOrderId\":\"" + gwOrderId + "\",\"gatewayPaymentId\":\"mock_wh_pay_01\",\"event\":\"payment.captured\"}";

        // Invalid signature -> 401
        given().contentType(ContentType.JSON)
                .header("X-Webhook-Signature", "forged-signature")
                .body(payload)
                .when().post("/api/v1/payments/webhook/mock")
                .then().statusCode(401);

        // Valid HMAC signature -> 200 SUCCESS
        String validSig = gatewayProvider.computeMockWebhookSignature(payload);
        given().contentType(ContentType.JSON)
                .header("X-Webhook-Signature", validSig)
                .body(payload)
                .when().post("/api/v1/payments/webhook/mock")
                .then().statusCode(200)
                .body("status", equalTo("SUCCESS"))
                .body("reconciled", equalTo(true));
    }

    @Test
    @Order(6)
    void allEightSecurityLabScenariosAndDpdpWorkflowsAndSwaggerPass() {
        String custToken = loginAndGetToken("customer@securepay.demo", "Customer@12345");
        String adminToken = loginAndGetToken("admin@securepay.demo", "Admin@12345");

        for (String code : List.of(
                "TEST_1_AMOUNT_TAMPERING", "TEST_2_IDENTITY_MANIPULATION", "TEST_3_JWT_TAMPERING",
                "TEST_4_PRIVILEGE_ESCALATION", "TEST_5_STATUS_MANIPULATION", "TEST_6_IDOR_ORDER_PARAM",
                "TEST_7_REPLAY_ATTACK", "TEST_8_LOCAL_STORAGE_MANIPULATION")) {
            given().header("Authorization", "Bearer " + custToken)
                    .contentType(ContentType.JSON)
                    .body(Map.of("testCode", code, "mode", "ATTACK_SIMULATION"))
                    .when().post("/api/v1/lab/execute")
                    .then().statusCode(200)
                    .body("passed", equalTo(true));
        }

        // DPDP: Grant consent, submit erasure request -> legal retention hold triggered
        String consentId = given().header("Authorization", "Bearer " + custToken)
                .contentType(ContentType.JSON)
                .body(Map.of("purposeCode", "MARKETING_UPDATES", "purposeDescription", "Optional product security advisories", "consentVersion", "v1.1"))
                .when().post("/api/v1/dpdp/consents")
                .then().statusCode(201).body("status", equalTo("GRANTED"))
                .extract().path("id");

        given().header("Authorization", "Bearer " + custToken)
                .when().post("/api/v1/dpdp/consents/" + consentId + "/withdraw")
                .then().statusCode(200).body("status", equalTo("WITHDRAWN"));

        String reqId = given().header("Authorization", "Bearer " + custToken)
                .contentType(ContentType.JSON)
                .body(Map.of("requestType", "DATA_ERASURE", "requestDetails", "Please erase my personal data"))
                .when().post("/api/v1/dpdp/requests")
                .then().statusCode(201)
                .body("legalRetentionHold", equalTo(true))
                .extract().path("id");

        given().header("Authorization", "Bearer " + adminToken)
                .contentType(ContentType.JSON)
                .body(Map.of("status", "COMPLETED", "resolutionNotes", "Processed with statutory financial retention"))
                .when().patch("/api/v1/dpdp/requests/" + reqId)
                .then().statusCode(200)
                .body("status", equalTo("PARTIALLY_COMPLETED"));

        // Vulnerable lab MUST be disabled by default (404)
        given().when().get("/api/lab-vulnerable/banner")
                .then().statusCode(anyOf(equalTo(404), equalTo(403)));

        // OpenAPI v3 spec accessible
        given().when().get("/v3/api-docs")
                .then().statusCode(200)
                .body("info.title", equalTo("SecurePay Integrity Lab API"));
    }

    @Test
    @Order(7)
    void logoutRevokesJwtAndRefreshRotationDetectsReuse() {
        Response loginRes = given().contentType(ContentType.JSON)
                .body(Map.of("email", "customer2@securepay.demo", "password", "Customer@12345"))
                .when().post("/api/v1/auth/login")
                .then().statusCode(200).extract().response();

        String access1 = loginRes.path("accessToken");
        String refresh1 = loginRes.path("refreshToken");

        // Rotate refresh token
        Response refreshRes = given().contentType(ContentType.JSON)
                .body(Map.of("refreshToken", refresh1))
                .when().post("/api/v1/auth/refresh")
                .then().statusCode(200)
                .body("accessToken", notNullValue())
                .extract().response();

        String access2 = refreshRes.path("accessToken");

        // Reusing already-rotated refresh1 MUST fail with 401 (reuse detection revokes family)
        given().contentType(ContentType.JSON)
                .body(Map.of("refreshToken", refresh1))
                .when().post("/api/v1/auth/refresh")
                .then().statusCode(401);

        // Logout invalidates access2 immediately
        given().header("Authorization", "Bearer " + access2)
                .when().post("/api/v1/auth/logout")
                .then().statusCode(200);

        given().header("Authorization", "Bearer " + access2)
                .when().get("/api/v1/auth/me")
                .then().statusCode(401);
    }
}
