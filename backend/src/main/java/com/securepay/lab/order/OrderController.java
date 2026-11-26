package com.securepay.lab.order;

import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Order Management", description = "Server-side GST/amount calculation and immutable order snapshots with BOLA ownership enforcement")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create order (prices and GST calculated exclusively by backend from PostgreSQL)")
    public OrderService.OrderCreationResult createOrder(@AuthenticationPrincipal AuthenticatedUser principal,
                                                        @Valid @RequestBody OrderService.CreateOrderRequest req,
                                                        HttpServletRequest httpReq) {
        return orderService.createOrder(principal, req, httpReq.getRemoteAddr());
    }

    @GetMapping
    @Operation(summary = "List orders (customer sees own orders; admin sees all)")
    public Page<Order> listOrders(@AuthenticationPrincipal AuthenticatedUser principal,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "25") int size) {
        return orderService.listOrders(principal, PageRequest.of(page, Math.min(Math.max(size, 1), 100)));
    }

    @GetMapping("/{orderReference}")
    @Operation(summary = "Get order by reference (cross-customer access blocked with 403 IDOR)")
    public Order getOrder(@AuthenticationPrincipal AuthenticatedUser principal,
                          @PathVariable String orderReference,
                          HttpServletRequest httpReq) {
        return orderService.getOrderByReference(principal, orderReference, httpReq.getRemoteAddr());
    }
}
