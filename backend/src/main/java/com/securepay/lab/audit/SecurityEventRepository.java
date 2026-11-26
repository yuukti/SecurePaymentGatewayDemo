package com.securepay.lab.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SecurityEventRepository extends JpaRepository<SecurityEvent, UUID> {
    Page<SecurityEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<SecurityEvent> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
    long countByEventType(String eventType);
    long countByEventTypeIn(List<String> eventTypes);
    long countByDetectionResult(String detectionResult);

    @Query("""
        SELECT e FROM SecurityEvent e
        WHERE (:eventType IS NULL OR e.eventType = :eventType)
          AND (:severity IS NULL OR e.severity = :severity)
          AND (:userCode IS NULL OR e.userCode = :userCode)
          AND (:fromTime IS NULL OR e.createdAt >= :fromTime)
          AND (:toTime IS NULL OR e.createdAt <= :toTime)
        ORDER BY e.createdAt DESC
    """)
    Page<SecurityEvent> search(
            @Param("eventType") String eventType,
            @Param("severity") String severity,
            @Param("userCode") String userCode,
            @Param("fromTime") Instant fromTime,
            @Param("toTime") Instant toTime,
            Pageable pageable
    );
}
