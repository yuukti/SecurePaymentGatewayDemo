package com.securepay.lab.integration;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IntegrationClientRepository extends JpaRepository<IntegrationClient, UUID> {
    Optional<IntegrationClient> findByClientId(String clientId);
    List<IntegrationClient> findAllByOrderByClientIdAsc();
}
