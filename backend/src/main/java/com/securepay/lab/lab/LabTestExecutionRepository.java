package com.securepay.lab.lab;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LabTestExecutionRepository extends JpaRepository<LabTestExecution, UUID> {
    Page<LabTestExecution> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<LabTestExecution> findByExecutedByOrderByCreatedAtDesc(UUID executedBy, Pageable pageable);
    List<LabTestExecution> findTop50ByOrderByCreatedAtDesc();
}
