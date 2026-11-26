package com.securepay.lab.unit;

import com.securepay.lab.common.MoneyUtils;
import com.securepay.lab.config.SecurePayProperties;
import com.securepay.lab.payment.PaymentGatewayProvider;
import com.securepay.lab.security.JwtService;
import com.securepay.lab.security.RsaKeyProvider;
import com.securepay.lab.security.TokenBlacklistService;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyAndJwtUnitTest {

    private JwtService jwtService;
    private TokenBlacklistService blacklistService;
    private PaymentGatewayProvider gatewayProvider;

    @BeforeEach
    void setUp() {
        SecurePayProperties props = new SecurePayProperties(
                new SecurePayProperties.Jwt("securepay-integrity-lab", "securepay-api", 900, 604800, "", ""),
                new SecurePayProperties.Security(List.of("https://localhost"), true, 5, 15, 20, 300),
                new SecurePayProperties.Payment("MOCK", "TestMockWebhookSecret_2026!", "", "", ""),
                new SecurePayProperties.Lab(false),
                new SecurePayProperties.Seed(true)
        );
        RsaKeyProvider rsaKeyProvider = new RsaKeyProvider(props);
        blacklistService = new TokenBlacklistService();
        jwtService = new JwtService(rsaKeyProvider, props, blacklistService);
        gatewayProvider = new PaymentGatewayProvider(props);
    }

    @Test
    void premiumServiceGstCalculationUsesExactBigDecimal() {
        BigDecimal base = new BigDecimal("1500.00");
        BigDecimal subtotal = MoneyUtils.subtotal(base, 1);
        BigDecimal gst = MoneyUtils.gstAmount(subtotal, new BigDecimal("18.00"));
        BigDecimal total = MoneyUtils.total(subtotal, gst);

        assertThat(subtotal).isEqualByComparingTo("1500.00");
        assertThat(gst).isEqualByComparingTo("270.00");
        assertThat(total).isEqualByComparingTo("1770.00");
    }

    @Test
    void jwtIssueAndVerifySucceedsForValidRs256Token() {
        UUID uid = UUID.randomUUID();
        JwtService.IssuedToken issued = jwtService.issueAccessToken(uid, "CUST-1001", "customer@securepay.demo", List.of("CUSTOMER"));
        JwtService.VerifiedClaims claims = jwtService.parseAndVerify(issued.token());

        assertThat(claims.userId()).isEqualTo(uid);
        assertThat(claims.userCode()).isEqualTo("CUST-1001");
        assertThat(claims.roles()).containsExactly("CUSTOMER");
    }

    @Test
    void jwtTamperedPayloadIsRejected() {
        UUID uid = UUID.randomUUID();
        JwtService.IssuedToken issued = jwtService.issueAccessToken(uid, "CUST-1001", "customer@securepay.demo", List.of("CUSTOMER"));
        String[] parts = issued.token().split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"" + uid + "\",\"userCode\":\"CUST-1001\",\"roles\":[\"ADMIN\"],\"iss\":\"securepay-integrity-lab\",\"aud\":\"securepay-api\",\"exp\":4102444800}")
                        .getBytes(StandardCharsets.UTF_8)
        );
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThatThrownBy(() -> jwtService.parseAndVerify(forged))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void jwtAlgNoneTokenIsRejected() {
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"" + UUID.randomUUID() + "\",\"roles\":[\"ADMIN\"],\"iss\":\"securepay-integrity-lab\",\"aud\":\"securepay-api\",\"exp\":4102444800}")
                        .getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> jwtService.parseAndVerify(header + "." + payload + "."))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void revokedJwtIsRejectedImmediately() {
        JwtService.IssuedToken issued = jwtService.issueAccessToken(UUID.randomUUID(), "CUST-1001", "customer@securepay.demo", List.of("CUSTOMER"));
        blacklistService.revoke(issued.jti(), issued.expiresAt());

        assertThatThrownBy(() -> jwtService.parseAndVerify(issued.token()))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("revoked");
    }

    @Test
    void mockGatewayHmacVerificationRejectsTamperedAmount() {
        var approval = gatewayProvider.simulateMockProviderAuthorization("mock_ord_123", new BigDecimal("1770.00"));
        assertThat(gatewayProvider.verifyPaymentSignature("MOCK", "mock_ord_123", approval.gatewayPaymentId(),
                new BigDecimal("1770.00"), approval.signature())).isTrue();
        assertThat(gatewayProvider.verifyPaymentSignature("MOCK", "mock_ord_123", approval.gatewayPaymentId(),
                new BigDecimal("1.00"), approval.signature())).isFalse();
    }
}
