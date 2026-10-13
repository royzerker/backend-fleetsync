package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.BillingRequests.PaymentCreateRequest;
import com.fleetsync.dto.request.BillingRequests.PaymentFilter;
import com.fleetsync.dto.response.BillingResponses.PaymentResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.Payment;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.PaymentStatus;
import com.fleetsync.event.DashboardKpisChangedEvent;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.BillingMapper;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.PaymentRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.security.ClientScope;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertTarget;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.PaymentService;
import com.fleetsync.service.SequenceService;
import com.fleetsync.service.SequenceService.BusinessSequence;
import com.fleetsync.service.billing.InvoiceStatusRules;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    /** RN-08-08: medios que exigen número de operación. */
    private static final Set<PaymentMethod> NEEDS_REFERENCE =
            EnumSet.of(PaymentMethod.TRANSFERENCIA, PaymentMethod.DEPOSITO, PaymentMethod.YAPE, PaymentMethod.PLIN);
    private static final String PAYMENT_ENTITY = "payment";

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final UserAccountRepository userRepository;
    private final SequenceService sequenceService;
    private final AuditService auditService;
    private final AlertService alertService;
    private final ClientScope clientScope;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final BillingMapper mapper;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> list(PaymentFilter filter, Pageable pageable) {
        PaymentFilter scoped = clientScope.restrictedClientId()
                .map(clientId -> new PaymentFilter(filter.q(), filter.status(), filter.method(), clientId,
                        filter.invoiceId(), filter.from(), filter.to()))
                .orElse(filter);
        return PageResponse.from(paymentRepository.findAll(toSpecification(scoped), pageable), mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse get(UUID id) {
        Payment payment = paymentRepository.findWithDetailsById(id).orElseThrow(() -> ResourceNotFoundException.of("Pago", id));
        clientScope.requireAccess(payment.getInvoice().getContract().getClient().getId(), "Pago", id);
        return mapper.toResponse(payment);
    }

    /** Con la factura bloqueada: dos pagos simultáneos que exceden el saldo → solo uno pasa (PRD-08 §11). */
    @Override
    @Transactional
    public PaymentResponse register(PaymentCreateRequest request) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(request.invoiceId())
                .orElseThrow(() -> ResourceNotFoundException.of("Factura", request.invoiceId()));
        if (invoice.getStatus() == InvoiceStatus.ANULADA || invoice.getStatus() == InvoiceStatus.PAGADA) {
            throw new BusinessRuleException(INVOICE_NOT_PAYABLE, "La factura está "
                    + invoice.getStatus().name().toLowerCase(Locale.ROOT) + " y no admite pagos.");
        }
        LocalDate today = LocalDate.now(clock);
        if (request.paymentDate().isBefore(invoice.getIssueDate()) || request.paymentDate().isAfter(today)) {
            throw new BusinessRuleException(INVALID_PAYMENT_DATE,
                    "La fecha de pago debe estar entre la emisión de la factura y hoy.");
        }
        if (NEEDS_REFERENCE.contains(request.paymentMethod()) && request.operationReference() == null) {
            throw new BusinessRuleException(OPERATION_REFERENCE_REQUIRED,
                    "Ingresa el número de operación para pagos por " + request.paymentMethod().name().toLowerCase(Locale.ROOT) + ".");
        }
        BigDecimal paid = paymentRepository.sumByInvoiceAndStatus(invoice.getId(), PaymentStatus.REGISTRADO);
        BigDecimal balance = invoice.getTotalAmount().subtract(paid);
        if (request.amount().compareTo(balance) > 0) {
            throw new BusinessRuleException(PAYMENT_EXCEEDS_BALANCE,
                    "El monto supera el saldo de la factura (S/ " + balance.toPlainString() + ").");
        }

        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setAmount(request.amount());
        payment.setPaymentDate(request.paymentDate());
        payment.setPaymentMethod(request.paymentMethod());
        payment.setOperationReference(request.operationReference());
        payment.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        payment.setReceiptNumber(String.format("REC-%05d", sequenceService.next(BusinessSequence.PAYMENT_RECEIPT)));
        payment.setRegisteredBy(userRepository.getReferenceById(currentUserProvider.currentUserId()));
        paymentRepository.save(payment);

        recalculate(invoice, paid.add(request.amount()), today);
        auditService.record(AuditAction.CREATE, PAYMENT_ENTITY, payment.getId(), null,
                values("receipt", payment.getReceiptNumber(), "invoice", invoice.getInvoiceNumber(),
                        "amount", payment.getAmount(), "method", payment.getPaymentMethod()));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("PAYMENT_REGISTERED", Instant.now(clock)));
        paymentRepository.flush();
        return get(payment.getId());
    }

    @Override
    @Transactional
    public PaymentResponse voidPayment(UUID id, String reason) {
        Payment payment = paymentRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Pago", id));
        Invoice invoice = invoiceRepository.findByIdForUpdate(payment.getInvoice().getId()).orElseThrow();
        if (payment.getStatus() == PaymentStatus.ANULADO) {
            throw new BusinessRuleException("INVALID_STATUS_TRANSITION", "El pago ya está anulado.");
        }
        payment.setStatus(PaymentStatus.ANULADO);
        payment.setVoidedReason(reason);
        payment.setVoidedAt(Instant.now(clock));
        paymentRepository.flush();

        BigDecimal paid = paymentRepository.sumByInvoiceAndStatus(invoice.getId(), PaymentStatus.REGISTRADO);
        recalculate(invoice, paid, LocalDate.now(clock));
        auditService.record(AuditAction.STATUS_CHANGE, PAYMENT_ENTITY, id, values("status", PaymentStatus.REGISTRADO),
                values("status", PaymentStatus.ANULADO, "reason", reason));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("PAYMENT_VOIDED", Instant.now(clock)));
        invoiceRepository.flush();
        return get(id);
    }

    /** RN-08-06; al quedar PAGADA se cierran sus alertas (RN-09-04). */
    private void recalculate(Invoice invoice, BigDecimal paid, LocalDate today) {
        InvoiceStatus previous = invoice.getStatus();
        InvoiceStatus next = InvoiceStatusRules.statusFor(previous, invoice.getTotalAmount(), paid, invoice.getDueDate(), today);
        if (next != previous) {
            invoice.setStatus(next);
            auditService.record(AuditAction.STATUS_CHANGE, "invoice", invoice.getId(), values("status", previous),
                    values("status", next));
        }
        if (next == InvoiceStatus.PAGADA) {
            alertService.resolveAutomatically(InvoiceServiceImpl.INVOICE_ALERTS, AlertTarget.invoice(invoice.getId()));
        }
    }

    private static Specification<Payment> toSpecification(PaymentFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            var invoice = root.join("invoice", JoinType.INNER);
            var contract = invoice.join("contract", JoinType.INNER);
            var client = contract.join("client", JoinType.INNER);
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.method() != null) {
                predicates.add(cb.equal(root.get("paymentMethod"), filter.method()));
            }
            if (filter.clientId() != null) {
                predicates.add(cb.equal(client.get("id"), filter.clientId()));
            }
            if (filter.invoiceId() != null) {
                predicates.add(cb.equal(invoice.get("id"), filter.invoiceId()));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("paymentDate"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("paymentDate"), filter.to()));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String like = "%" + filter.q().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("receiptNumber")), like),
                        cb.like(cb.lower(contract.get("contractNumber")), like),
                        cb.like(cb.lower(client.get("fullName")), like)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
