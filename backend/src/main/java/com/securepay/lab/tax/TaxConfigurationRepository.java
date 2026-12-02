package com.securepay.lab.tax;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TaxConfigurationRepository extends JpaRepository<TaxConfiguration, UUID> {
    List<TaxConfiguration> findAllByOrderByTaxCodeAsc();
    List<TaxConfiguration> findByActiveTrueAndApplicableScopeInOrderByTaxCodeAsc(List<String> scopes);
    boolean existsByTaxCodeIgnoreCase(String taxCode);
}
