package com.securepay.lab.dpdp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PrivacyRequestRepository extends JpaRepository<PrivacyRequest, UUID> {
    List<PrivacyRequest> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<PrivacyRequest> findAllByOrderByCreatedAtDesc();
    long countByRequestTypeAndStatus(String requestType, String status);
    long countByUserIdAndRequestTypeAndStatus(UUID userId, String requestType, String status);
}
