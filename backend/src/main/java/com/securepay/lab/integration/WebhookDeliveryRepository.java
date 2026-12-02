package com.securepay.lab.integration;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, UUID> {
    Page<WebhookDelivery> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<WebhookDelivery> findByClientIdOrderByCreatedAtDesc(String clientId, Pageable pageable);
}
