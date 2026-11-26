package com.securepay.lab.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PricingHistoryRepository extends JpaRepository<PricingHistory, UUID> {
    List<PricingHistory> findByProductIdOrderByCreatedAtDesc(UUID productId);
}
