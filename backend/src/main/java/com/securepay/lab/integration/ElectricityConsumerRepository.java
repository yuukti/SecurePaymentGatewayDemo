package com.securepay.lab.integration;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface ElectricityConsumerRepository extends JpaRepository<ElectricityConsumer, UUID>, JpaSpecificationExecutor<ElectricityConsumer> {
    Optional<ElectricityConsumer> findByAccountNumber(String accountNumber);
    long countByDiscomCode(String discomCode);
    long countByDiscomCodeAndMeterType(String discomCode, String meterType);
}
