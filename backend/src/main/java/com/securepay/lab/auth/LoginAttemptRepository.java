package com.securepay.lab.auth;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, UUID> {
    Page<LoginAttempt> findAllByOrderByCreatedAtDesc(Pageable pageable);
    long countBySuccess(boolean success);
}
