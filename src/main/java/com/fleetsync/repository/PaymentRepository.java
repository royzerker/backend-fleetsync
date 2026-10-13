package com.fleetsync.repository;

import com.fleetsync.repository.projection.KpiProjections.MethodAmount;
import com.fleetsync.repository.projection.KpiProjections.DailyAmount;
import com.fleetsync.repository.projection.KpiProjections.CategoryAmount;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.Payment;
import com.fleetsync.entity.enums.PaymentStatus;

public interface PaymentRepository extends JpaRepository<Payment, UUID>, JpaSpecificationExecutor<Payment> {

    Optional<Payment> findByReceiptNumber(String receiptNumber);

    /** Σ pagos REGISTRADO de la factura (RN-08-06). */
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.invoice.id = :invoiceId and p.status = :status")
    BigDecimal sumByInvoiceAndStatus(UUID invoiceId, PaymentStatus status);

    @EntityGraph(attributePaths = "registeredBy")
    List<Payment> findByInvoiceIdOrderByCreatedAtAsc(UUID invoiceId);

    @EntityGraph(attributePaths = { "invoice", "invoice.contract", "invoice.contract.client", "registeredBy" })
    Optional<Payment> findWithDetailsById(UUID id);

    @Override
    @EntityGraph(attributePaths = { "invoice", "invoice.contract", "invoice.contract.client", "registeredBy" })
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    /** Ingresos cobrados de un rango; nunca incluye pagos ANULADO (PRD-10 caso 4). */
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.status = :status"
            + " and p.paymentDate between :from and :to")
    BigDecimal sumByStatusAndPaymentDateBetween(PaymentStatus status, LocalDate from, LocalDate to);

    @Query("select new com.fleetsync.repository.projection.KpiProjections$DailyAmount(p.paymentDate, sum(p.amount))"
            + " from Payment p where p.status = :status and p.paymentDate between :from and :to"
            + " group by p.paymentDate order by p.paymentDate")
    List<DailyAmount> sumDailyByStatus(PaymentStatus status, LocalDate from, LocalDate to);

    @Query("select new com.fleetsync.repository.projection.KpiProjections$MethodAmount(p.paymentMethod, sum(p.amount))"
            + " from Payment p where p.status = :status and p.paymentDate between :from and :to"
            + " group by p.paymentMethod order by sum(p.amount) desc")
    List<MethodAmount> sumByMethod(PaymentStatus status, LocalDate from, LocalDate to);

    @Query("select new com.fleetsync.repository.projection.KpiProjections$CategoryAmount(cat.name, sum(p.amount))"
            + " from Payment p join p.invoice i join i.contract c join c.vehicle v join v.category cat"
            + " where p.status = :status and p.paymentDate between :from and :to"
            + " group by cat.name order by sum(p.amount) desc")
    List<CategoryAmount> sumByCategory(PaymentStatus status, LocalDate from, LocalDate to);
}
