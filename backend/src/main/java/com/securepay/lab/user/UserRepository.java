package com.securepay.lab.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByUserCode(String userCode);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUserCode(String userCode);
    Page<User> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("SELECT COUNT(DISTINCT u) FROM User u JOIN u.roles r WHERE r.name = 'CUSTOMER'")
    long countCustomers();
}
