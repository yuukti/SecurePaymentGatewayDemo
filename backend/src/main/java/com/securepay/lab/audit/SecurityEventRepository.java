package com.securepay.lab.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface SecurityEventRepository extends JpaRepository<SecurityEvent, UUID>, JpaSpecificationExecutor<SecurityEvent> {
    Page<SecurityEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<SecurityEvent> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
    long countByEventType(String eventType);
    long countByEventTypeIn(List<String> eventTypes);
    long countByDetectionResult(String detectionResult);
}
