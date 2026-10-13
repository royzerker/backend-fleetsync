package com.fleetsync.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.response.ClientResponses.ClientDelinquency;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.Payment;
import com.fleetsync.entity.enums.ClientPaymentStatus;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentStatus;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.projection.InvoiceBalance;

import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;

/**
 * Morosidad calculada desde las facturas (PRD-02 RN-02-03): MOROSO si existe al
 * menos una factura no anulada con saldo > 0 y vencimiento anterior a hoy.
 * Es el único lugar donde se define "moroso" (PRD-10 RN-10-01).
 */
@Service
@RequiredArgsConstructor
public class ClientDelinquencyService {

    private static final ClientDelinquency NO_DEBT =
            new ClientDelinquency(BigDecimal.ZERO, BigDecimal.ZERO, 0, ClientPaymentStatus.AL_DIA);

    private final InvoiceRepository invoiceRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Map<UUID, ClientDelinquency> forClients(Collection<UUID> clientIds) {
        LocalDate today = LocalDate.now(clock);
        Map<UUID, List<InvoiceBalance>> byClient = invoiceRepository.findBalancesByClientIds(clientIds).stream()
                .collect(Collectors.groupingBy(InvoiceBalance::clientId));
        return clientIds.stream().collect(Collectors.toMap(Function.identity(),
                id -> summarize(byClient.getOrDefault(id, List.of()), today), (a, b) -> a));
    }

    @Transactional(readOnly = true)
    public ClientDelinquency forClient(UUID clientId) {
        return forClients(List.of(clientId)).get(clientId);
    }

    /** Facturas vencidas con saldo de todos los clientes: base de "clientes morosos" (PRD-10). */
    @Transactional(readOnly = true)
    public List<InvoiceBalance> pastDueInvoices() {
        LocalDate today = LocalDate.now(clock);
        return invoiceRepository.findPastDueBalances(today, PaymentStatus.REGISTRADO, InvoiceStatus.ANULADA).stream()
                .filter(invoice -> invoice.isOverdue(today))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InvoiceBalance> invoicesOf(UUID clientId) {
        return invoiceRepository.findBalancesByClientIds(List.of(clientId));
    }

    public ClientDelinquency summarize(List<InvoiceBalance> invoices, LocalDate today) {
        if (invoices.isEmpty()) {
            return NO_DEBT;
        }
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal overdue = BigDecimal.ZERO;
        long maxDays = 0;
        for (InvoiceBalance invoice : invoices) {
            if (invoice.status() == InvoiceStatus.ANULADA || invoice.balanceDue().signum() <= 0) {
                continue;
            }
            total = total.add(invoice.balanceDue());
            if (invoice.isOverdue(today)) {
                overdue = overdue.add(invoice.balanceDue());
                maxDays = Math.max(maxDays, invoice.daysOverdue(today));
            }
        }
        return new ClientDelinquency(total, overdue, maxDays,
                overdue.signum() > 0 ? ClientPaymentStatus.MOROSO : ClientPaymentStatus.AL_DIA);
    }

    /** Filtro de BD para listar clientes por estado de pago con paginación correcta. */
    public Specification<Client> hasPaymentStatus(ClientPaymentStatus status) {
        return (root, query, cb) -> {
            LocalDate today = LocalDate.now(clock);
            Subquery<UUID> overdueInvoice = query.subquery(UUID.class);
            Root<Invoice> invoice = overdueInvoice.from(Invoice.class);

            Subquery<BigDecimal> paid = overdueInvoice.subquery(BigDecimal.class);
            Root<Payment> payment = paid.from(Payment.class);
            paid.select(cb.coalesce(cb.sum(payment.get("amount")), BigDecimal.ZERO)).where(
                    cb.equal(payment.get("invoice"), invoice),
                    cb.equal(payment.get("status"), PaymentStatus.REGISTRADO));

            overdueInvoice.select(invoice.get("id")).where(
                    cb.equal(invoice.get("contract").get("client"), root),
                    cb.notEqual(invoice.get("status"), InvoiceStatus.ANULADA),
                    cb.lessThan(invoice.get("dueDate"), today),
                    cb.greaterThan(invoice.get("totalAmount"), paid));

            var exists = cb.exists(overdueInvoice);
            return status == ClientPaymentStatus.MOROSO ? exists : cb.not(exists);
        };
    }

    /**
     * Ordena por saldo vencido (HU-02-01). Spring Data aplica el {@code Sort} del
     * {@code Pageable} después de la Specification, así que el service quita la
     * propiedad {@code overdueAmount} del Sort y la ordena aquí.
     */
    public Specification<Client> orderByOverdueAmount(boolean ascending) {
        return (root, query, cb) -> {
            if (Long.class != query.getResultType() && long.class != query.getResultType()) {
                LocalDate today = LocalDate.now(clock);
                Subquery<BigDecimal> billed = query.subquery(BigDecimal.class);
                Root<Invoice> invoice = billed.from(Invoice.class);
                billed.select(cb.coalesce(cb.sum(invoice.get("totalAmount")), BigDecimal.ZERO)).where(
                        cb.equal(invoice.get("contract").get("client"), root),
                        cb.notEqual(invoice.get("status"), InvoiceStatus.ANULADA),
                        cb.lessThan(invoice.get("dueDate"), today));

                Subquery<BigDecimal> paid = query.subquery(BigDecimal.class);
                Root<Payment> payment = paid.from(Payment.class);
                paid.select(cb.coalesce(cb.sum(payment.get("amount")), BigDecimal.ZERO)).where(
                        cb.equal(payment.get("invoice").get("contract").get("client"), root),
                        cb.equal(payment.get("status"), PaymentStatus.REGISTRADO),
                        cb.notEqual(payment.get("invoice").get("status"), InvoiceStatus.ANULADA),
                        cb.lessThan(payment.get("invoice").get("dueDate"), today));

                var overdue = cb.diff(billed, paid);
                query.orderBy(ascending ? cb.asc(overdue) : cb.desc(overdue), cb.asc(root.get("fullName")));
            }
            return null;
        };
    }
}
