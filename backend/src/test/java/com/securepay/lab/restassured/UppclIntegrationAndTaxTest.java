package com.securepay.lab.restassured;

import com.securepay.lab.integration.UppclIntegrationService;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class UppclIntegrationAndTaxTest {

    private static final String PHP_CLIENT_ID = "UPPCL-PHP-PORTAL";
    private static final String PHP_SECRET = "DemoSecret_PhpPortal_HMAC_2026!";

    @LocalServerPort
    private int port;

    @Autowired
    private UppclIntegrationService integrationService;

    @BeforeEach
    void setup() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
    }

    @Test
    void seeds125UppclConsumersAcrossAll5DiscomsWith10PostpaidAnd15PrepaidEach() {
        Response res = given()
                .when().get("/api/v1/integrations/uppcl/summary")
                .then().statusCode(200)
                .body("totalConsumers", equalTo(125))
                .body("discoms.size()", equalTo(5))
                .extract().response();

        List<Map<String, Object>> discoms = res.path("discoms");
        for (Map<String, Object> d : discoms) {
            org.assertj.core.api.Assertions.assertThat(d.get("total")).isEqualTo(25);
            org.assertj.core.api.Assertions.assertThat(d.get("postpaid")).isEqualTo(10);
            org.assertj.core.api.Assertions.assertThat(d.get("prepaid")).isEqualTo(15);
        }
    }

    @Test
    void inboundWebhookRejectsInvalidSignatureAndStaleTimestamp() {
        String body = "{\"accountNumber\":\"1100000001\"}";
        String nowTs = String.valueOf(Instant.now().getEpochSecond());

        // Bad signature -> 401
        given().contentType(ContentType.JSON)
                .header("X-Client-Id", PHP_CLIENT_ID)
                .header("X-Timestamp", nowTs)
                .header("X-Webhook-Signature", "forged-hmac-signature")
                .header("Idempotency-Key", "bad-sig-" + UUID.randomUUID())
                .body(body)
                .when().post("/api/v1/integrations/webhooks/create-order-payment")
                .then().statusCode(401)
                .body("securityEventId", notNullValue());

        // Stale timestamp (>300s old) -> 401
        String staleTs = String.valueOf(Instant.now().getEpochSecond() - 600);
        String staleSig = integrationService.computeHmac(staleTs + "." + body, PHP_SECRET);
        given().contentType(ContentType.JSON)
                .header("X-Client-Id", PHP_CLIENT_ID)
                .header("X-Timestamp", staleTs)
                .header("X-Webhook-Signature", staleSig)
                .header("Idempotency-Key", "stale-" + UUID.randomUUID())
                .body(body)
                .when().post("/api/v1/integrations/webhooks/create-order-payment")
                .then().statusCode(401);
    }

    @Test
    void postpaidWebhookDefeatsAmountTamperingAppliesConfigurableMultiTaxAndPrepaidGeneratesStsToken() {
        // 1. Admin enables UP_ELECTRICITY_DUTY (5%) and GREEN_ENERGY_CESS (flat ₹15)
        String adminToken = given().contentType(ContentType.JSON)
                .body(Map.of("email", "admin@securepay.demo", "password", "Admin@12345"))
                .when().post("/api/v1/auth/login").then().statusCode(200).extract().path("accessToken");

        given().header("Authorization", "Bearer " + adminToken)
                .contentType(ContentType.JSON)
                .body(Map.of("active", true))
                .when().patch("/api/v1/taxes/44444444-4444-4444-4444-444444444402/status")
                .then().statusCode(200).body("active", equalTo(true));

        given().header("Authorization", "Bearer " + adminToken)
                .contentType(ContentType.JSON)
                .body(Map.of("active", true))
                .when().patch("/api/v1/taxes/44444444-4444-4444-4444-444444444403/status")
                .then().statusCode(200).body("active", equalTo(true));

        // 2. Fetch authoritative KESCO postpaid consumer bill with multi-tax applied (account 5500000001)
        Number expectedTotal = given()
                .when().get("/api/v1/integrations/uppcl/consumers/5500000001")
                .then().statusCode(200)
                .body("consumer.discomCode", equalTo("KESCO"))
                .body("consumer.meterType", equalTo("POSTPAID"))
                .body("taxCalculation.totalTaxAmount", greaterThan(15.0f))
                .extract().path("taxCalculation.grandTotal");

        // 3. Submit signed inbound webhook with TAMPERED amount=1.00 -> backend MUST enforce authoritative total!
        String tamperBody = "{\"accountNumber\":\"5500000001\",\"amount\":1.00}";
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String sig = integrationService.computeHmac(ts + "." + tamperBody, PHP_SECRET);
        String idemKey = "kesco-post-" + UUID.randomUUID();

        String payRef = given().contentType(ContentType.JSON)
                .header("X-Client-Id", PHP_CLIENT_ID)
                .header("X-Timestamp", ts)
                .header("X-Webhook-Signature", sig)
                .header("Idempotency-Key", idemKey)
                .body(tamperBody)
                .when().post("/api/v1/integrations/webhooks/create-order-payment")
                .then().statusCode(201)
                .body("discomCode", equalTo("KESCO"))
                .body("authoritativeAmount", equalTo(expectedTotal.floatValue()))
                .body("tamperingDetected", equalTo(true))
                .body("securityEventId", notNullValue())
                .extract().path("paymentReference");

        // Replay with same Idempotency-Key returns existing payment idempotently
        given().contentType(ContentType.JSON)
                .header("X-Client-Id", PHP_CLIENT_ID)
                .header("X-Timestamp", ts)
                .header("X-Webhook-Signature", sig)
                .header("Idempotency-Key", idemKey)
                .body(tamperBody)
                .when().post("/api/v1/integrations/webhooks/create-order-payment")
                .then().statusCode(200)
                .body("idempotentReplay", equalTo(true))
                .body("paymentReference", equalTo(payRef));

        // 4. Prepaid tamper (< ₹100) rejected with 400
        String badPrepaid = "{\"accountNumber\":\"4400000015\",\"amount\":1.00}";
        String sigBadPre = integrationService.computeHmac(ts + "." + badPrepaid, PHP_SECRET);
        given().contentType(ContentType.JSON)
                .header("X-Client-Id", PHP_CLIENT_ID)
                .header("X-Timestamp", ts)
                .header("X-Webhook-Signature", sigBadPre)
                .header("Idempotency-Key", "puvvnl-bad-" + UUID.randomUUID())
                .body(badPrepaid)
                .when().post("/api/v1/integrations/webhooks/create-order-payment")
                .then().statusCode(400)
                .body("securityEventId", notNullValue());

        // 5. Valid Prepaid recharge (PuVVNL A/C 4400000015, ₹500) + settlement -> returns 20-digit STS token
        String validPrepaid = "{\"accountNumber\":\"4400000015\",\"amount\":500.00}";
        String sigPre = integrationService.computeHmac(ts + "." + validPrepaid, PHP_SECRET);
        String prePayRef = given().contentType(ContentType.JSON)
                .header("X-Client-Id", PHP_CLIENT_ID)
                .header("X-Timestamp", ts)
                .header("X-Webhook-Signature", sigPre)
                .header("Idempotency-Key", "puvvnl-pre-" + UUID.randomUUID())
                .body(validPrepaid)
                .when().post("/api/v1/integrations/webhooks/create-order-payment")
                .then().statusCode(201)
                .body("principalAmount", equalTo(500.00f))
                .body("totalTaxAmount", equalTo(15.00f))
                .body("authoritativeAmount", equalTo(515.00f))
                .extract().path("paymentReference");

        String compBody = "{\"paymentReference\":\"" + prePayRef + "\"}";
        String sigComp = integrationService.computeHmac(ts + "." + compBody, PHP_SECRET);
        given().contentType(ContentType.JSON)
                .header("X-Client-Id", PHP_CLIENT_ID)
                .header("X-Timestamp", ts)
                .header("X-Webhook-Signature", sigComp)
                .body(compBody)
                .when().post("/api/v1/integrations/webhooks/complete-mock-payment")
                .then().statusCode(200)
                .body("status", equalTo("SUCCESS"))
                .body("stsToken", matchesPattern("\\d{4}-\\d{4}-\\d{4}-\\d{4}-\\d{4}"));

        // Reset optional taxes back to default OFF so other tests stay clean
        given().header("Authorization", "Bearer " + adminToken).contentType(ContentType.JSON)
                .body(Map.of("active", false)).patch("/api/v1/taxes/44444444-4444-4444-4444-444444444402/status");
        given().header("Authorization", "Bearer " + adminToken).contentType(ContentType.JSON)
                .body(Map.of("active", false)).patch("/api/v1/taxes/44444444-4444-4444-4444-444444444403/status");
    }
}
