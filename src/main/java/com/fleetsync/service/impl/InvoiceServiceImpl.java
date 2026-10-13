package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.dto.request.BillingRequests.InvoiceCreateRequest;
import com.fleetsync.dto.request.BillingRequests.InvoiceFilter;
import com.fleetsync.dto.response.BillingResponses.InvoiceResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceSummaryResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceTotalsResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.Payment;
import com.fleetsync.entity.SlaComplianceRecord;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.InvoiceDocumentType;
import com.fleetsync.entity.enums.InvoiceItemType;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentStatus;
import com.fleetsync.event.DashboardKpisChangedEvent;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.BillingMapper;
import com.fleetsync.mapper.SlaMapper;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.PaymentRepository;
import com.fleetsync.repository.SlaComplianceRecordRepository;
import com.fleetsync.repository.projection.InvoiceBalance;
import com.fleetsync.security.ClientScope;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.InvoiceService;
import com.fleetsync.service.SequenceService;
import com.fleetsync.service.SequenceService.BusinessSequence;
import com.fleetsync.service.billing.BillingCalculator;
import com.fleetsync.service.billing.BillingCalculator.Charge;
import com.fleetsync.service.billing.BillingCalculator.Period;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceServiceImpl implements InvoiceService {

    /** Las alertas de factura se cierran solas al pagarla o anularla (RN-09-04). */
    public static final Set<AlertType> INVOICE_ALERTS = EnumSet.of(AlertType.FACTURA_POR_VENCER, AlertType.FACTURA_VENCIDA);
    private static final Set<InvoiceStatus> OPEN = EnumSet.of(InvoiceStatus.PENDIENTE, InvoiceStatus.PARCIAL);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String INVOICE_ENTITY = "invoice";
    private static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final SlaComplianceRecordRepository slaComplianceRepository;
    private final ContractRepository contractRepository;
    private final SequenceService sequenceService;
    private final BillingCalculator calculator;
    private final AuditService auditService;
    private final AlertService alertService;
    private final ClientScope clientScope;
    private final ApplicationEventPublisher eventPublisher;
    private final BillingMapper mapper;
    private final FleetsyncProperties properties;
    private final Clock clock;

    // ------------------------------------------------------------------ emisión automática

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Invoice issueInitialInvoice(Contract contract) {
        Period first = BillingCalculator.periods(contract.getBillingFrequency(), contract.getStartDate(),
                contract.getEndDate()).getFirst();
        return issue(contract, first, List.of(rentalCharge(contract, first)), null, false);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Invoice> issueClosingInvoice(Contract contract, List<Charge> charges) {
        if (charges.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(issue(contract, null, charges, "Factura de cierre del contrato " + contract.getContractNumber(),
                true));
    }

    @Override
    @Transactional
    public int issueDuePeriodInvoices(UUID contractId, LocalDate today) {
        Contract contract = contractRepository.findWithDetailsById(contractId).orElseThrow();
        if (contract.getStatus() != ContractStatus.ACTIVO || contract.getBillingFrequency() == BillingFrequency.UNICA) {
            return 0;
        }
        int issued = 0;
        // Se emiten también los periodos atrasados (si el job no corrió algún día); nunca después de end_date.
        for (Period period : BillingCalculator.periods(contract.getBillingFrequency(), contract.getStartDate(),
                contract.getEndDate())) {
            if (!period.start().isAfter(today)
                    && !invoiceRepository.existsByContractIdAndBillingPeriodStart(contractId, period.start())) {
                issue(contract, period, List.of(rentalCharge(contract, period)), null, true);
                issued++;
            }
        }
        return issued;
    }

    @Override
    @Transactional
    public boolean markOverdueIfDue(UUID invoiceId, LocalDate today) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId).orElseThrow();
        if (!OPEN.contains(invoice.getStatus()) || !invoice.getDueDate().isBefore(today)) {
            return false;
        }
        InvoiceStatus previous = invoice.getStatus();
        invoice.setStatus(InvoiceStatus.VENCIDA);
        auditService.record(AuditAction.STATUS_CHANGE, INVOICE_ENTITY, invoiceId, values("status", previous),
                values("status", InvoiceStatus.VENCIDA));
        BigDecimal balance = invoice.getTotalAmount()
                .subtract(paymentRepository.sumByInvoiceAndStatus(invoiceId, PaymentStatus.REGISTRADO));
        long daysOverdue = ChronoUnit.DAYS.between(invoice.getDueDate(), today);
        alertService.raise(new AlertRequest(AlertType.FACTURA_VENCIDA,
                daysOverdue > 30 ? AlertSeverity.CRITICA : null,
                "Factura " + invoice.getInvoiceNumber() + " vencida",
                "El cliente " + invoice.getContract().getClient().getFullName() + " tiene un saldo vencido de S/ "
                        + balance.toPlainString(),
                AlertTarget.invoice(invoiceId), invoice.getDueDate()));
        return true;
    }

    @Override
    @Transactional
    public boolean remindDueSoon(UUID invoiceId) {
        Invoice invoice = invoiceRepository.findWithDetailsById(invoiceId).orElseThrow();
        if (!OPEN.contains(invoice.getStatus())) {
            return false;
        }
        return alertService.raise(new AlertRequest(AlertType.FACTURA_POR_VENCER, null,
                "Factura " + invoice.getInvoiceNumber() + " vence el " + invoice.getDueDate().format(DATE),
                "Saldo pendiente de " + invoice.getContract().getClient().getFullName() + ": S/ "
                        + invoice.getTotalAmount().subtract(paymentRepository.sumByInvoiceAndStatus(invoiceId,
                                PaymentStatus.REGISTRADO)).toPlainString(),
                AlertTarget.invoice(invoiceId), invoice.getDueDate())).isPresent();
    }

    // ------------------------------------------------------------------ consulta

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InvoiceSummaryResponse> list(InvoiceFilter filter, Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        Page<Invoice> page = invoiceRepository.findAll(toSpecification(scoped(filter), today), pageable);
        Map<UUID, InvoiceBalance> balances = balances(page.getContent().stream().map(Invoice::getId).toList());
        return PageResponse.from(page, invoice -> mapper.toSummary(invoice, balances.get(invoice.getId()), today));
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceTotalsResponse totals(InvoiceFilter filter) {
        LocalDate today = LocalDate.now(clock);
        List<UUID> ids = invoiceRepository.findAll(toSpecification(scoped(filter), today)).stream()
                .map(Invoice::getId).toList();
        BigDecimal billed = BigDecimal.ZERO;
        BigDecimal collected = BigDecimal.ZERO;
        BigDecimal balance = BigDecimal.ZERO;
        BigDecimal overdue = BigDecimal.ZERO;
        for (InvoiceBalance row : invoiceRepository.findBalancesByInvoiceIds(ids)) {
            if (row.status() == InvoiceStatus.ANULADA) {
                continue;
            }
            billed = billed.add(row.totalAmount());
            collected = collected.add(row.paidAmount());
            balance = balance.add(row.balanceDue().max(BigDecimal.ZERO));
            if (row.isOverdue(today)) {
                overdue = overdue.add(row.balanceDue());
            }
        }
        return new InvoiceTotalsResponse(ids.size(), billed, collected, balance, overdue);
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceResponse get(UUID id) {
        Invoice invoice = findAccessible(id);
        List<Payment> payments = paymentRepository.findByInvoiceIdOrderByCreatedAtAsc(id);
        return mapper.toResponse(invoice, balances(List.of(id)).get(id), payments, LocalDate.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    public List<InvoiceSummaryResponse> forContract(UUID contractId) {
        Contract contract = contractRepository.findById(contractId)
                .orElseThrow(() -> ResourceNotFoundException.of("Contrato", contractId));
        clientScope.requireAccess(contract.getClient().getId(), "Contrato", contractId);
        InvoiceFilter filter = new InvoiceFilter(null, null, null, contractId, null, null, false, false);
        LocalDate today = LocalDate.now(clock);
        List<Invoice> invoices = invoiceRepository.findAll(toSpecification(filter, today),
                Pageable.unpaged(Sort.by("issueDate", "sequenceNumber"))).getContent();
        Map<UUID, InvoiceBalance> balances = balances(invoices.stream().map(Invoice::getId).toList());
        return invoices.stream().map(i -> mapper.toSummary(i, balances.get(i.getId()), today)).toList();
    }

    // ------------------------------------------------------------------ manual y anulación

    @Override
    @Transactional
    public InvoiceResponse create(InvoiceCreateRequest request) {
        Contract contract = contractRepository.findWithDetailsById(request.contractId())
                .orElseThrow(() -> ResourceNotFoundException.of("Contrato", request.contractId()));
        if (contract.getStatus() == ContractStatus.PENDIENTE) {
            throw new BusinessRuleException(INVALID_CONTRACT_STATUS,
                    "No se puede facturar un contrato pendiente de entrega.");
        }
        List<Charge> charges = request.items().stream()
                .map(line -> new Charge(line.itemType(), line.description().trim(), line.quantity(), line.unitPriceWithTax()))
                .toList();
        Invoice invoice = issue(contract, null, charges, blankToNull(request.notes()), false);
        return get(invoice.getId());
    }

    @Override
    @Transactional
    public InvoiceResponse voidInvoice(UUID id, String reason) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(id).orElseThrow(() -> ResourceNotFoundException.of("Factura", id));
        if (invoice.getStatus() == InvoiceStatus.ANULADA) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION, "La factura ya está anulada.");
        }
        if (paymentRepository.sumByInvoiceAndStatus(id, PaymentStatus.REGISTRADO).signum() > 0) {
            throw new BusinessRuleException(INVOICE_HAS_PAYMENTS,
                    "La factura tiene pagos registrados. Anúlalos antes de anular la factura.");
        }
        InvoiceStatus previous = invoice.getStatus();
        invoice.setStatus(InvoiceStatus.ANULADA);
        invoice.setNotes(appendNote(invoice.getNotes(), "Anulada: " + reason));
        auditService.record(AuditAction.STATUS_CHANGE, INVOICE_ENTITY, id, values("status", previous),
                values("status", InvoiceStatus.ANULADA, "reason", reason));
        alertService.resolveAutomatically(INVOICE_ALERTS, AlertTarget.invoice(id));
        // Los descuentos SLA de la factura anulada vuelven a quedar pendientes para la siguiente (RN-07-05).
        slaComplianceRepository.releasePenalties(id);
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("INVOICE_VOIDED", Instant.now(clock)));
        invoiceRepository.flush();
        return get(id);
    }

    // ------------------------------------------------------------------ auxiliares

    /**
     * Crea la factura con serie y correlativo según el tipo de cliente (RN-08-01 a RN-08-05).
     * {@code withSlaDiscounts}: agrega los descuentos SLA pendientes (RN-08-09, RN-07-05).
     */
    private Invoice issue(Contract contract, Period period, List<Charge> baseCharges, String notes,
            boolean withSlaDiscounts) {
        List<Charge> charges = new ArrayList<>(baseCharges);
        List<SlaComplianceRecord> discounted = withSlaDiscounts ? addSlaDiscounts(contract, charges) : List.of();
        boolean company = contract.getClient().getClientType() == ClientType.EMPRESA;
        LocalDate today = LocalDate.now(clock);
        Invoice invoice = new Invoice();
        invoice.setContract(contract);
        invoice.setDocumentType(company ? InvoiceDocumentType.FACTURA : InvoiceDocumentType.BOLETA);
        invoice.setSeries(company ? "F001" : "B001");
        invoice.setSequenceNumber((int) sequenceService.next(company ? BusinessSequence.INVOICE_F001 : BusinessSequence.INVOICE_B001));
        invoice.setIssueDate(today);
        invoice.setDueDate(today.plusDays(properties.billing().invoiceDueDays()));
        if (period != null) {
            invoice.setBillingPeriodStart(period.start());
            invoice.setBillingPeriodEnd(period.end());
        }
        invoice.setStatus(InvoiceStatus.PENDIENTE);
        invoice.setNotes(notes);
        calculator.applyCharges(invoice, charges);
        invoiceRepository.save(invoice);
        discounted.forEach(record -> record.setPenaltyInvoice(invoice));
        auditService.record(AuditAction.CREATE, INVOICE_ENTITY, invoice.getId(), null,
                values("number", invoice.getInvoiceNumber(), "contract", contract.getContractNumber(),
                        "total", invoice.getTotalAmount()));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("INVOICE_ISSUED", Instant.now(clock)));
        log.info("Factura {} emitida para {} por S/ {}", invoice.getInvoiceNumber(), contract.getContractNumber(),
                invoice.getTotalAmount());
        return invoice;
    }

    /**
     * Agrega una línea DESCUENTO por cada incumplimiento de SLA con penalidad pendiente, sin
     * que el total quede negativo; las que no entran quedan para la siguiente factura.
     */
    private List<SlaComplianceRecord> addSlaDiscounts(Contract contract, List<Charge> charges) {
        BigDecimal room = charges.stream().map(Charge::grossAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<SlaComplianceRecord> applied = new ArrayList<>();
        for (SlaComplianceRecord record : slaComplianceRepository.findPendingPenalties(contract.getId())) {
            BigDecimal penalty = SlaMapper.penaltyAmount(record);
            if (penalty == null || penalty.compareTo(room) > 0) {
                continue;
            }
            String description = String.format(Locale.ROOT, "Descuento SLA %s del %s al %s (medido %s, umbral %s %s)",
                    record.getContractSla().getSlaMetric().getName(), record.getPeriodStart().format(DATE),
                    record.getPeriodEnd().format(DATE), record.getMeasuredValue().toPlainString(),
                    record.getContractSla().getSlaMetric().getComparisonOperator().symbol(),
                    record.getContractSla().getThresholdValue().toPlainString());
            charges.add(new Charge(InvoiceItemType.DESCUENTO, description.length() > 255 ? description.substring(0, 255)
                    : description, BigDecimal.ONE, penalty.negate()));
            room = room.subtract(penalty);
            applied.add(record);
        }
        return applied;
    }

    /** Línea de alquiler del periodo: una sola línea con el importe del periodo (como el seed). */
    private static Charge rentalCharge(Contract contract, Period period) {
        Vehicle vehicle = contract.getVehicle();
        String description = String.format(Locale.ROOT, "Alquiler %s %s %s - %s al %s (%d días × S/ %s)",
                vehicle.getModel().getBrand().getName(), vehicle.getModel().getName(), vehicle.getPlate(),
                period.start().format(DATE), period.end().format(DATE), period.days(), contract.getDailyRate().toPlainString());
        BigDecimal amount = contract.getDailyRate().multiply(BigDecimal.valueOf(period.days()));
        return new Charge(InvoiceItemType.ALQUILER, description, BigDecimal.ONE, amount);
    }

    private Invoice findAccessible(UUID id) {
        Invoice invoice = invoiceRepository.findWithDetailsById(id).orElseThrow(() -> ResourceNotFoundException.of("Factura", id));
        clientScope.requireAccess(invoice.getContract().getClient().getId(), "Factura", id);
        return invoice;
    }

    private Map<UUID, InvoiceBalance> balances(List<UUID> ids) {
        return invoiceRepository.findBalancesByInvoiceIds(ids).stream()
                .collect(Collectors.toMap(InvoiceBalance::invoiceId, Function.identity()));
    }

    /** CLIENTE: el filtro se fuerza a sus propias facturas (CLAUDE.md §6.5). */
    private InvoiceFilter scoped(InvoiceFilter filter) {
        return clientScope.restrictedClientId()
                .map(clientId -> new InvoiceFilter(filter.q(), filter.status(), clientId, filter.contractId(),
                        filter.from(), filter.to(), filter.withBalance(), filter.overdueOnly()))
                .orElse(filter);
    }

    private static Specification<Invoice> toSpecification(InvoiceFilter filter, LocalDate today) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            var contract = root.join("contract", JoinType.INNER);
            var client = contract.join("client", JoinType.INNER);
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.clientId() != null) {
                predicates.add(cb.equal(client.get("id"), filter.clientId()));
            }
            if (filter.contractId() != null) {
                predicates.add(cb.equal(contract.get("id"), filter.contractId()));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("issueDate"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("issueDate"), filter.to()));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String term = filter.q().trim().toLowerCase(Locale.ROOT);
                String like = "%" + term + "%";
                List<Predicate> any = new ArrayList<>(List.of(
                        cb.like(cb.lower(contract.get("contractNumber")), like),
                        cb.like(cb.lower(client.get("fullName")), like),
                        cb.like(cb.lower(client.get("documentNumber")), like)));
                parseNumber(term).ifPresent(n -> any.add(cb.equal(root.get("sequenceNumber"), n)));
                predicates.add(cb.or(any.toArray(Predicate[]::new)));
            }
            if (filter.withBalance() || filter.overdueOnly()) {
                predicates.add(cb.notEqual(root.get("status"), InvoiceStatus.ANULADA));
                predicates.add(cb.greaterThan(root.get("totalAmount"), paidSubquery(root, query, cb)));
            }
            if (filter.overdueOnly()) {
                predicates.add(cb.lessThan(root.get("dueDate"), today));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Subquery<BigDecimal> paidSubquery(Root<Invoice> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        Subquery<BigDecimal> paid = query.subquery(BigDecimal.class);
        Root<Payment> payment = paid.from(Payment.class);
        paid.select(cb.coalesce(cb.sum(payment.get("amount")), BigDecimal.ZERO)).where(
                cb.equal(payment.get("invoice"), root),
                cb.equal(payment.get("status"), PaymentStatus.REGISTRADO));
        return paid;
    }

    /** Acepta "889", "00000889" o "B001-00000889". */
    private static Optional<Integer> parseNumber(String term) {
        String digits = term.contains("-") ? term.substring(term.lastIndexOf('-') + 1) : term;
        return digits.matches("\\d{1,9}") ? Optional.of(Integer.parseInt(digits)) : Optional.empty();
    }

    static String appendNote(String notes, String entry) {
        String combined = notes == null || notes.isBlank() ? entry : notes + " | " + entry;
        return combined.length() <= 255 ? combined : combined.substring(combined.length() - 255);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
