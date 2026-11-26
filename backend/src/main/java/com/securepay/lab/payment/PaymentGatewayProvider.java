package com.securepay.lab.payment;

import com.securepay.lab.config.SecurePayProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Payment gateway abstraction supporting repeatable Mock Gateway (default, no external credentials)
 * and optional Razorpay Sandbox HMAC signature verification.
 */
@Component
public class PaymentGatewayProvider {

    private final SecurePayProperties properties;

    public PaymentGatewayProvider(SecurePayProperties properties) {
        this.properties = properties;
    }

    public String activeProviderName() {
        String configured = properties.payment().provider();
        if ("RAZORPAY".equalsIgnoreCase(configured)
                && properties.payment().razorpayKeyId() != null && !properties.payment().razorpayKeyId().isBlank()
                && properties.payment().razorpayKeySecret() != null && !properties.payment().razorpayKeySecret().isBlank()) {
            return "RAZORPAY";
        }
        return "MOCK";
    }

    public GatewayOrderResult createGatewayOrder(String orderReference, BigDecimal authoritativeAmount, String currency) {
        String provider = activeProviderName();
        String prefix = "RAZORPAY".equals(provider) ? "order_rzp_" : "mock_ord_";
        String gatewayOrderId = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return new GatewayOrderResult(provider, gatewayOrderId, authoritativeAmount, currency);
    }

    /**
     * Simulates the trusted Mock Payment Provider checkout completion, returning a provider-signed
     * payment ID and HMAC-SHA256 signature bound to the authoritative backend amount.
     */
    public MockGatewayApproval simulateMockProviderAuthorization(String gatewayOrderId, BigDecimal authoritativeAmount) {
        String gatewayPaymentId = "mock_pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        String payload = gatewayOrderId + "|" + gatewayPaymentId + "|" + authoritativeAmount.toPlainString();
        String sig = hmacSha256(payload, signingSecret("MOCK"));
        return new MockGatewayApproval(gatewayOrderId, gatewayPaymentId, authoritativeAmount, sig);
    }

    public boolean verifyPaymentSignature(String provider, String gatewayOrderId, String gatewayPaymentId,
                                          BigDecimal authoritativeAmount, String suppliedSignature) {
        if (suppliedSignature == null || suppliedSignature.isBlank()
                || gatewayOrderId == null || gatewayPaymentId == null) {
            return false;
        }
        String payload = "RAZORPAY".equalsIgnoreCase(provider)
                ? gatewayOrderId + "|" + gatewayPaymentId
                : gatewayOrderId + "|" + gatewayPaymentId + "|" + authoritativeAmount.toPlainString();
        String expected = hmacSha256(payload, signingSecret(provider));
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                suppliedSignature.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    public boolean verifyWebhookSignature(String provider, String rawBody, String suppliedSignature) {
        if (suppliedSignature == null || suppliedSignature.isBlank() || rawBody == null) {
            return false;
        }
        String secret = "RAZORPAY".equalsIgnoreCase(provider)
                && properties.payment().razorpayWebhookSecret() != null
                && !properties.payment().razorpayWebhookSecret().isBlank()
                ? properties.payment().razorpayWebhookSecret()
                : properties.payment().mockWebhookSecret();
        String expected = hmacSha256(rawBody, secret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                suppliedSignature.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    public String computeMockWebhookSignature(String rawBody) {
        return hmacSha256(rawBody, properties.payment().mockWebhookSecret());
    }

    public String createGatewayRefund(String provider, String gatewayPaymentId, BigDecimal amount) {
        String prefix = "RAZORPAY".equalsIgnoreCase(provider) ? "rfnd_rzp_" : "mock_rfnd_";
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private String signingSecret(String provider) {
        if ("RAZORPAY".equalsIgnoreCase(provider)
                && properties.payment().razorpayKeySecret() != null
                && !properties.payment().razorpayKeySecret().isBlank()) {
            return properties.payment().razorpayKeySecret();
        }
        return properties.payment().mockWebhookSecret();
    }

    private String hmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 computation failed", ex);
        }
    }

    public record GatewayOrderResult(String provider, String gatewayOrderId, BigDecimal amount, String currency) {}
    public record MockGatewayApproval(String gatewayOrderId, String gatewayPaymentId, BigDecimal amount, String signature) {}
}
