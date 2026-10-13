package com.fleetsync.repository;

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
}
