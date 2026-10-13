package com.fleetsync.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.ContractSla;
import com.fleetsync.entity.SlaMetric;
import com.fleetsync.entity.enums.ContractStatus;

public interface ContractSlaRepository extends JpaRepository<ContractSla, UUID> {
    boolean existsByContractAndSlaMetric(Contract contract, SlaMetric slaMetric);

    boolean existsByContractIdAndSlaMetricId(UUID contractId, UUID slaMetricId);

    @EntityGraph(attributePaths = "slaMetric")
    List<ContractSla> findByContractIdOrderByCreatedAtAsc(UUID contractId);

    @EntityGraph(attributePaths = { "slaMetric", "contract.client", "contract.vehicle" })
    Optional<ContractSla> findWithDetailsById(UUID id);

    /** SLA activos a medir: contratos en curso o cerrados desde {@code closedSince} (HU-07-03). */
    @Query("select s.id from ContractSla s where s.active = true and (s.contract.status in :running"
            + " or (s.contract.status in :closed and s.contract.actualReturnDate >= :closedSince))")
    List<UUID> findIdsToMeasure(Collection<ContractStatus> running, Collection<ContractStatus> closed,
            LocalDate closedSince);
}
