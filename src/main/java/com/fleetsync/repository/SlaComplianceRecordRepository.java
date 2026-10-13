package com.fleetsync.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.SlaComplianceRecord;

public interface SlaComplianceRecordRepository extends JpaRepository<SlaComplianceRecord, UUID>,
        JpaSpecificationExecutor<SlaComplianceRecord> {

    boolean existsByContractSlaIdAndPeriodStartAndPeriodEnd(UUID contractSlaId, LocalDate periodStart,
            LocalDate periodEnd);

    boolean existsByContractSlaId(UUID contractSlaId);

    @EntityGraph(attributePaths = { "contractSla.slaMetric", "contractSla.contract.client", "contractSla.contract.vehicle",
            "penaltyInvoice" })
    Optional<SlaComplianceRecord> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = { "contractSla.slaMetric", "contractSla.contract.client", "contractSla.contract.vehicle",
            "penaltyInvoice" })
    List<SlaComplianceRecord> findByContractSlaIdOrderByPeriodEndDesc(UUID contractSlaId);

    @EntityGraph(attributePaths = "penaltyInvoice")
    List<SlaComplianceRecord> findByContractSlaContractIdOrderByPeriodEndDesc(UUID contractId);

    @Override
    @EntityGraph(attributePaths = { "contractSla.slaMetric", "contractSla.contract.client", "contractSla.contract.vehicle",
            "penaltyInvoice" })
    Page<SlaComplianceRecord> findAll(Specification<SlaComplianceRecord> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = { "contractSla.slaMetric", "contractSla.contract" })
    List<SlaComplianceRecord> findAll(Specification<SlaComplianceRecord> spec);

    /** Incumplimientos con penalidad aún no descontada del contrato (HU-07-05, RN-07-05). */
    @Query("select r from SlaComplianceRecord r join fetch r.contractSla s join fetch s.slaMetric"
            + " where s.contract.id = :contractId and r.compliant = false and s.penaltyPct > 0"
            + " and r.penaltyInvoice is null order by r.periodEnd, r.measuredAt")
    List<SlaComplianceRecord> findPendingPenalties(UUID contractId);

    /** Al anular una factura, sus descuentos SLA vuelven a quedar pendientes. */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("update SlaComplianceRecord r set r.penaltyInvoice = null where r.penaltyInvoice.id = :invoiceId")
    int releasePenalties(UUID invoiceId);

    long countByPeriodEndBetween(LocalDate from, LocalDate to);

    long countByCompliantTrueAndPeriodEndBetween(LocalDate from, LocalDate to);
}
