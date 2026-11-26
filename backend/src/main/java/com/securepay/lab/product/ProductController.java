package com.securepay.lab.product;

import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products & Pricing", description = "Authoritative server-side product catalog, BigDecimal INR pricing, GST, and pricing history")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(summary = "List products (customers see active products; admins can include inactive)")
    public List<Product> listProducts(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @RequestParam(defaultValue = "false") boolean includeInactive) {
        return productService.listProducts(includeInactive, principal);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get product by ID")
    public Product getProduct(@PathVariable UUID id) {
        return productService.getProduct(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a new product (Admin only)")
    public Product createProduct(@AuthenticationPrincipal AuthenticatedUser admin,
                                 @Valid @RequestBody ProductService.ProductCreateRequest req,
                                 HttpServletRequest httpReq) {
        return productService.createProduct(admin, req, httpReq.getRemoteAddr());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update product details and pricing with immutable pricing history (Admin only)")
    public Product updateProduct(@AuthenticationPrincipal AuthenticatedUser admin,
                                 @PathVariable UUID id,
                                 @Valid @RequestBody ProductService.ProductUpdateRequest req,
                                 HttpServletRequest httpReq) {
        return productService.updateProduct(admin, id, req, httpReq.getRemoteAddr());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Enable or disable a product (Admin only)")
    public Product updateStatus(@AuthenticationPrincipal AuthenticatedUser admin,
                                @PathVariable UUID id,
                                @RequestBody StatusRequest req,
                                HttpServletRequest httpReq) {
        return productService.setActive(admin, id, req.active(), httpReq.getRemoteAddr());
    }

    @GetMapping("/{id}/pricing-history")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "View audited pricing and GST change history (Admin only)")
    public List<PricingHistory> getPricingHistory(@PathVariable UUID id) {
        return productService.getPricingHistory(id);
    }

    public record StatusRequest(boolean active) {}
}
