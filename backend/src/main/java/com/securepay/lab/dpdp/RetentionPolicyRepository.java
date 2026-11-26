package com.securepay.lab.dpdp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RetentionPolicyRepository extends JpaRepository<RetentionPolicy, UUID> {
    List<RetentionPolicy> findAllByOrderByDataCategoryAsc();
}
