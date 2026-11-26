package com.securepay.lab.product;

import com.securepay.lab.audit.AuditService;
import com.securepay.lab.common.AppExceptions;
import com.securepay.lab.common.MoneyUtils;
import com.securepay.lab.security.AuthenticatedUser;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final PricingHistoryRepository pricingHistoryRepository;
    private final AuditService auditService;

    public ProductService(ProductRepository productRepository,
                          PricingHistoryRepository pricingHistoryRepository,
                          AuditService auditService) {
        this.productRepository = productRepository;
        this.pricingHistoryRepository = pricingHistoryRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Product> listProducts(boolean includeInactive, AuthenticatedUser principal) {
        if (includeInactive && principal.isAdmin()) {
            return productRepository.findAllByOrderByBasePriceAsc();
        }
        return productRepository.findByActiveTrueOrderByBasePriceAsc();
    }

    @Transactional(readOnly = true)
    public Product getProduct(UUID id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Product not found."));
    }

    @Transactional
    public Product createProduct(AuthenticatedUser admin, ProductCreateRequest req, String ip) {
        String code = req.productCode().trim().toUpperCase();
        if (productRepository.existsByProductCodeIgnoreCase(code)) {
            throw new AppExceptions.ConflictException("Product code already exists: " + code);
        }
        Product p = new Product();
        p.setProductCode(code);
        p.setName(req.name().trim());
        p.setDescription(req.description().trim());
        p.setBasePrice(MoneyUtils.scale(req.basePrice()));
        p.setGstPercentage(MoneyUtils.scale(req.gstPercentage()));
        p.setActive(true);
        Product saved = productRepository.save(p);

        auditService.recordAudit(admin.getId(), admin.getUserCode(), "PRODUCT_CREATED",
                "PRODUCT", saved.getProductCode(), ip,
                "{\"basePrice\":" + saved.getBasePrice() + ",\"gstPercentage\":" + saved.getGstPercentage() + "}");
        return saved;
    }

    @Transactional
    public Product updateProduct(AuthenticatedUser admin, UUID id, ProductUpdateRequest req, String ip) {
        Product p = getProduct(id);
        BigDecimal oldPrice = p.getBasePrice();
        BigDecimal oldGst = p.getGstPercentage();
        BigDecimal newPrice = MoneyUtils.scale(req.basePrice());
        BigDecimal newGst = MoneyUtils.scale(req.gstPercentage());

        p.setName(req.name().trim());
        p.setDescription(req.description().trim());
        p.setBasePrice(newPrice);
        p.setGstPercentage(newGst);
        Product saved = productRepository.save(p);

        if (oldPrice.compareTo(newPrice) != 0 || oldGst.compareTo(newGst) != 0) {
            PricingHistory ph = new PricingHistory();
            ph.setProductId(saved.getId());
            ph.setOldPrice(oldPrice);
            ph.setNewPrice(newPrice);
            ph.setOldGstPercentage(oldGst);
            ph.setNewGstPercentage(newGst);
            ph.setChangedBy(admin.getId());
            ph.setChangeReason(req.changeReason() != null ? req.changeReason().trim() : "Admin pricing update");
            pricingHistoryRepository.save(ph);
        }

        auditService.recordAudit(admin.getId(), admin.getUserCode(), "PRODUCT_UPDATED",
                "PRODUCT", saved.getProductCode(), ip,
                "{\"oldPrice\":" + oldPrice + ",\"newPrice\":" + newPrice + ",\"oldGst\":" + oldGst + ",\"newGst\":" + newGst + "}");
        return saved;
    }

    @Transactional
    public Product setActive(AuthenticatedUser admin, UUID id, boolean active, String ip) {
        Product p = getProduct(id);
        p.setActive(active);
        Product saved = productRepository.save(p);
        auditService.recordAudit(admin.getId(), admin.getUserCode(),
                active ? "PRODUCT_ENABLED" : "PRODUCT_DISABLED", "PRODUCT", saved.getProductCode(), ip, "{}");
        return saved;
    }

    @Transactional(readOnly = true)
    public List<PricingHistory> getPricingHistory(UUID id) {
        getProduct(id);
        return pricingHistoryRepository.findByProductIdOrderByCreatedAtDesc(id);
    }

    public record ProductCreateRequest(
            @NotBlank @Size(max = 40) String productCode,
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 2000) String description,
            @NotNull @DecimalMin("0.01") @DecimalMax("10000000.00") BigDecimal basePrice,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal gstPercentage
    ) {}

    public record ProductUpdateRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 2000) String description,
            @NotNull @DecimalMin("0.01") @DecimalMax("10000000.00") BigDecimal basePrice,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal gstPercentage,
            @Size(max = 255) String changeReason
    ) {}
}
