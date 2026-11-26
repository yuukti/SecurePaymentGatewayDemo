package com.securepay.lab.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID> {
    List<Product> findByActiveTrueOrderByBasePriceAsc();
    List<Product> findAllByOrderByBasePriceAsc();
    Optional<Product> findByProductCode(String productCode);
    boolean existsByProductCodeIgnoreCase(String productCode);
    long countByActiveTrue();
}
