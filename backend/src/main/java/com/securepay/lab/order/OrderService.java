package com.securepay.lab.order;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.securepay.lab.audit.AuditService;
import com.securepay.lab.audit.SecurityEvent;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.common.MoneyUtils;
import com.securepay.lab.product.Product;
import com.securepay.lab.product.ProductRepository;
import com.securepay.lab.security.AuthenticatedUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final AuditService auditService;

    public OrderService(OrderRepository orderRepository,
                        ProductRepository productRepository,
                        AuditService auditService) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    /**
     * Authoritative server-side order creation.
     * Always computes base price, GST, and total from PostgreSQL product record.
     * Detects and blocks identity spoofing (customerId != authenticated principal) and logs amount tampering.
     */
    @Transactional
    public OrderCreationResult createOrder(AuthenticatedUser principal, CreateOrderRequest req, String ip) {
        // Detect customer identity manipulation attempt
        Object spoofedCust = req.getTamperedFields().getOrDefault("customerId", req.getTamperedFields().get("customerCode"));
        if (spoofedCust != null && !spoofedCust.toString().equalsIgnoreCase(principal.getUserCode())
                && !spoofedCust.toString().equalsIgnoreCase(principal.getId().toString())) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "IDENTITY_MANIPULATION", "HIGH",
                    "/api/v1/orders", "POST", 403, ip, "BLOCKED",
                    "Client attempted to create order for spoofed customer identity: " + spoofedCust
            );
            throw new AppExceptions.ForbiddenAccessException(
                    "Customer identity is derived exclusively from the authenticated session; spoofed customerId rejected.",
                    ev.getEventReference()
            );
        }

        Product product = productRepository.findById(req.getProductId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Product not found."));
        if (!product.isActive()) {
            throw new AppExceptions.BadRequestException("Selected product is currently unavailable.");
        }

        BigDecimal lineSubtotal = MoneyUtils.subtotal(product.getBasePrice(), req.getQuantity());
        BigDecimal lineGst = MoneyUtils.gstAmount(lineSubtotal, product.getGstPercentage());
        BigDecimal lineTotal = MoneyUtils.total(lineSubtotal, lineGst);

        String securityEventRef = null;
        boolean tamperingDetected = false;
        Object clientAmountObj = req.getTamperedFields().getOrDefault("amount",
                req.getTamperedFields().getOrDefault("totalAmount", req.getTamperedFields().get("clientAmount")));
        if (clientAmountObj != null) {
            try {
                BigDecimal supplied = MoneyUtils.scale(new BigDecimal(clientAmountObj.toString()));
                if (supplied.compareTo(lineTotal) != 0) {
                    tamperingDetected = true;
                    SecurityEvent ev = auditService.recordSecurityEvent(
                            principal.getId(), principal.getUserCode(), "PAYMENT_TAMPERING", "HIGH",
                            "/api/v1/orders", "POST", 201, ip, "BLOCKED",
                            "Client supplied tampered order amount INR " + supplied +
                                    " vs authoritative backend total INR " + lineTotal +
                                    ". Client amount ignored; order created with authoritative amount."
                    );
                    securityEventRef = ev.getEventReference();
                }
            } catch (NumberFormatException ignored) {
                tamperingDetected = true;
                SecurityEvent ev = auditService.recordSecurityEvent(
                        principal.getId(), principal.getUserCode(), "PAYMENT_TAMPERING", "MEDIUM",
                        "/api/v1/orders", "POST", 201, ip, "BLOCKED",
                        "Client supplied non-numeric tampered amount field; ignored in favor of DB pricing."
                );
                securityEventRef = ev.getEventReference();
            }
        }

        Order order = new Order();
        order.setCustomerId(principal.getId());
        order.setCustomerCode(principal.getUserCode());
        order.setSubtotalAmount(lineSubtotal);
        order.setGstAmount(lineGst);
        order.setTotalAmount(lineTotal);
        order.setCurrency("INR");
        order.setStatus("CREATED");

        OrderItem item = new OrderItem();
        item.setProductId(product.getId());
        item.setProductCodeSnapshot(product.getProductCode());
        item.setProductNameSnapshot(product.getName());
        item.setUnitPriceSnapshot(product.getBasePrice());
        item.setGstPercentageSnapshot(product.getGstPercentage());
        item.setQuantity(req.getQuantity());
        item.setLineSubtotal(lineSubtotal);
        item.setLineGstAmount(lineGst);
        item.setLineTotal(lineTotal);
        order.addItem(item);

        Order saved = orderRepository.save(order);
        auditService.recordAudit(principal.getId(), principal.getUserCode(), "ORDER_CREATED",
                "ORDER", saved.getOrderReference(), ip,
                "{\"productCode\":\"" + product.getProductCode() + "\",\"quantity\":" + req.getQuantity() +
                        ",\"totalAmount\":" + saved.getTotalAmount() + "}");

        return new OrderCreationResult(saved, tamperingDetected, securityEventRef);
    }

    @Transactional(readOnly = true)
    public Page<Order> listOrders(AuthenticatedUser principal, Pageable pageable) {
        if (principal.isAdmin()) {
            return orderRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(principal.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public Order getOrderByReference(AuthenticatedUser principal, String orderReference, String ip) {
        Order order = orderRepository.findByOrderReference(orderReference)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Order not found: " + orderReference));
        if (!principal.isAdmin() && !order.getCustomerId().equals(principal.getId())) {
            SecurityEvent ev = auditService.recordSecurityEvent(
                    principal.getId(), principal.getUserCode(), "IDOR_ATTEMPT", "HIGH",
                    "/api/v1/orders/" + orderReference, "GET", 403, ip, "BLOCKED",
                    "Customer " + principal.getUserCode() + " attempted to access order " + orderReference +
                            " owned by " + order.getCustomerCode()
            );
            throw new AppExceptions.ForbiddenAccessException(
                    "Access denied: you are not authorized to view this order.", ev.getEventReference());
        }
        return order;
    }

    public static class CreateOrderRequest {
        @NotNull
        private UUID productId;
        @Min(1) @Max(100)
        private int quantity = 1;

        private final Map<String, Object> tamperedFields = new HashMap<>();

        @JsonAnySetter
        public void captureExtra(String key, Object value) {
            tamperedFields.put(key, value);
        }

        public UUID getProductId() { return productId; }
        public void setProductId(UUID productId) { this.productId = productId; }
        public int getQuantity() { return quantity; }
        public void setQuantity(int quantity) { this.quantity = quantity; }
        public Map<String, Object> getTamperedFields() { return tamperedFields; }
    }

    public record OrderCreationResult(Order order, boolean tamperingDetected, String securityEventId) {}
}
