package com.fleetsync.repository;

import com.fleetsync.repository.projection.KpiProjections.DailyAmount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentStatus;
import com.fleetsync.repository.projection.InvoiceBalance;

import jakarta.persistence.LockModeType;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID>, JpaSpecificationExecutor<Invoice> {

    Optional<Invoice> findBySeriesAndSequenceNumber(String series, Integer sequenceNumber);

    /** Saldo por factura de los clientes indicados (todas las facturas, incluidas las anuladas). */
    @Query("""
            select new com.fleetsync.repository.projection.InvoiceBalance(
                i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate, i.dueDate,
                i.totalAmount, coalesce(sum(p.amount), 0), i.status)
            from Invoice i
            join i.contract c
            left join Payment p on p.invoice = i and p.status = :registered
            where c.client.id in :clientIds
            group by i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate,
                i.dueDate, i.totalAmount, i.status
            order by i.issueDate desc
            """)
    List<InvoiceBalance> findBalancesByClientIds(Collection<UUID> clientIds, PaymentStatus registered);

    default List<InvoiceBalance> findBalancesByClientIds(Collection<UUID> clientIds) {
        return clientIds.isEmpty() ? List.of() : findBalancesByClientIds(clientIds, PaymentStatus.REGISTRADO);
    }

    /** Saldos de las facturas indicadas (listados de CxC sin N+1). */
    @Query("""
            select new com.fleetsync.repository.projection.InvoiceBalance(
                i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate, i.dueDate,
                i.totalAmount, coalesce(sum(p.amount), 0), i.status)
            from Invoice i
            join i.contract c
            left join Payment p on p.invoice = i and p.status = :registered
            where i.id in :invoiceIds
            group by i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate,
                i.dueDate, i.totalAmount, i.status
            """)
    List<InvoiceBalance> findBalancesByInvoiceIds(Collection<UUID> invoiceIds, PaymentStatus registered);

    default List<InvoiceBalance> findBalancesByInvoiceIds(Collection<UUID> invoiceIds) {
        return invoiceIds.isEmpty() ? List.of() : findBalancesByInvoiceIds(invoiceIds, PaymentStatus.REGISTRADO);
    }

    /** Saldos de las facturas de los contratos indicados (tabla de alquileres y detalle). */
    @Query("""
            select new com.fleetsync.repository.projection.InvoiceBalance(
                i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate, i.dueDate,
                i.totalAmount, coalesce(sum(p.amount), 0), i.status)
            from Invoice i
            join i.contract c
            left join Payment p on p.invoice = i and p.status = :registered
            where c.id in :contractIds
            group by i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate,
                i.dueDate, i.totalAmount, i.status
            order by i.issueDate, i.sequenceNumber
            """)
    List<InvoiceBalance> findBalancesByContractIds(Collection<UUID> contractIds, PaymentStatus registered);

    default List<InvoiceBalance> findBalancesByContractIds(Collection<UUID> contractIds) {
        return contractIds.isEmpty() ? List.of() : findBalancesByContractIds(contractIds, PaymentStatus.REGISTRADO);
    }

    @EntityGraph(attributePaths = { "contract", "contract.client", "items" })
    Optional<Invoice> findWithDetailsById(UUID id);

    /** Bloquea la factura para registrar o anular pagos de forma consistente (CLAUDE.md §4.2). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findByIdForUpdate(UUID id);

    @Override
    @EntityGraph(attributePaths = { "contract", "contract.client" })
    Page<Invoice> findAll(Specification<Invoice> spec, Pageable pageable);

    /** Idempotencia de la facturación periódica (HU-08-02). */
    boolean existsByContractIdAndBillingPeriodStart(UUID contractId, LocalDate billingPeriodStart);

    @Query("select i.id from Invoice i where i.status in :statuses and i.dueDate < :date")
    List<UUID> findIdsByStatusInAndDueDateBefore(Collection<InvoiceStatus> statuses, LocalDate date);

    @Query("select i.id from Invoice i where i.status in :statuses and i.dueDate between :from and :to")
    List<UUID> findIdsByStatusInAndDueDateBetween(Collection<InvoiceStatus> statuses, LocalDate from, LocalDate to);

    /** Total facturado no anulado (denominador de TASA_MOROSIDAD). */
    @Query("select coalesce(sum(i.totalAmount), 0) from Invoice i where i.status <> :voided")
    BigDecimal sumTotalByStatusNot(InvoiceStatus voided);

    @Query("select new com.fleetsync.repository.projection.KpiProjections$DailyAmount(i.issueDate, sum(i.totalAmount))"
            + " from Invoice i where i.status <> :voided and i.issueDate between :from and :to"
            + " group by i.issueDate order by i.issueDate")
    List<DailyAmount> sumDailyIssued(InvoiceStatus voided, LocalDate from, LocalDate to);

    /** Facturas no anuladas vencidas antes de {@code today} con su saldo (saldo > 0 se filtra en Java). */
    @Query("""
            select new com.fleetsync.repository.projection.InvoiceBalance(
                i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate, i.dueDate,
                i.totalAmount, coalesce(sum(p.amount), 0), i.status)
            from Invoice i
            join i.contract c
            left join Payment p on p.invoice = i and p.status = :registered
            where i.status <> :voided and i.dueDate < :today
            group by i.id, c.client.id, c.id, c.contractNumber, i.series, i.sequenceNumber, i.issueDate,
                i.dueDate, i.totalAmount, i.status
            """)
    List<InvoiceBalance> findPastDueBalances(LocalDate today, PaymentStatus registered, InvoiceStatus voided);
}
