package com.fleetsync.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.ContractSla;
import com.fleetsync.entity.SlaMetric;

public interface ContractSlaRepository extends JpaRepository<ContractSla, UUID> {
    boolean existsByContractAndSlaMetric(Contract contract, SlaMetric slaMetric);
}
