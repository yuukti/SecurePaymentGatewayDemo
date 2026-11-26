package com.securepay.lab.dpdp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, UUID> {
    List<ConsentRecord> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<ConsentRecord> findAllByOrderByCreatedAtDesc();
    long countByStatus(String status);
    long countByUserIdAndStatus(UUID userId, String status);
}
