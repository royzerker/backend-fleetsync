package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.SlaRequests.ComplianceFilter;
import com.fleetsync.dto.request.SlaRequests.ComplianceRecordCreateRequest;
import com.fleetsync.dto.request.SlaRequests.ContractSlaCreateRequest;
import com.fleetsync.dto.request.SlaRequests.ContractSlaUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.SlaResponses.ComplianceRecordResponse;
import com.fleetsync.dto.response.SlaResponses.ComplianceSummaryResponse;
import com.fleetsync.dto.response.SlaResponses.ContractSlaResponse;
import com.fleetsync.dto.response.SlaResponses.SlaMetricResponse;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.ContractSla;
import com.fleetsync.entity.MaintenanceRecord;
import com.fleetsync.entity.SlaComplianceRecord;
import com.fleetsync.entity.SlaMetric;
import com.fleetsync.entity.VehicleInspection;
import com.fleetsync.entity.VehicleStatusHistory;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.InspectionType;
import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.MeasurementPeriod;
import com.fleetsync.event.DashboardKpisChangedEvent;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.SlaMapper;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.ContractSlaRepository;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.repository.SlaComplianceRecordRepository;
import com.fleetsync.repository.SlaMetricRepository;
import com.fleetsync.repository.VehicleInspectionRepository;
import com.fleetsync.repository.VehicleStatusHistoryRepository;
import com.fleetsync.security.ClientScope;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.SlaService;
import com.fleetsync.service.billing.BillingCalculator;
import com.fleetsync.service.sla.SlaCalculator;
import com.fleetsync.service.sla.SlaCalculator.SlaPeriod;
import com.fleetsync.service.sla.SlaCalculator.StatusChange;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class SlaServiceImpl implements SlaService {

    private static final Set<ContractStatus> EDITABLE = EnumSet.of(ContractStatus.PENDIENTE, ContractStatus.ACTIVO);
    private static final Set<ContractStatus> RUNNING = EnumSet.of(ContractStatus.ACTIVO, ContractStatus.VENCIDO);
    private static final Set<ContractStatus> CLOSED = EnumSet.of(ContractStatus.COMPLETADO, ContractStatus.CANCELADO);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final String SLA_ENTITY = "contract_sla";
    private static final String RECORD_ENTITY = "sla_compliance_record";

    private final ContractSlaRepository slaRepository;
    private final SlaMetricRepository metricRepository;
    private final SlaComplianceRecordRepository recordRepository;
    private final ContractRepository contractRepository;
    private final VehicleStatusHistoryRepository statusHistoryRepository;
    private final VehicleInspectionRepository inspectionRepository;
    private final MaintenanceRecordRepository maintenanceRepository;
    private final AlertService alertService;
    private final AuditService auditService;
    private final ClientScope clientScope;
    private final ApplicationEventPublisher eventPublisher;
    private final SlaMapper mapper;
    private final Clock clock;

    // ------------------------------------------------------------------ consulta

    @Override
    @Transactional(readOnly = true)
    public List<SlaMetricResponse> metrics() {
        return metricRepository.findAll().stream()
                .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                .map(mapper::toMetric).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContractSlaResponse> forContract(UUID contractId) {
        Contract contract = contractRepository.findWithDetailsById(contractId)
                .orElseThrow(() -> ResourceNotFoundException.of("Contrato", contractId));
        clientScope.requireAccess(contract.getClient().getId(), "Contrato", contractId);
        Map<UUID, List<SlaComplianceRecord>> records = recordRepository
                .findByContractSlaContractIdOrderByPeriodEndDesc(contractId).stream()
                .collect(Collectors.groupingBy(r -> r.getContractSla().getId()));
        return slaRepository.findByContractIdOrderByCreatedAtAsc(contractId).stream()
                .map(sla -> mapper.toContractSla(sla, records.getOrDefault(sla.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComplianceRecordResponse> records(UUID slaId) {
        findSla(slaId);
        return recordRepository.findByContractSlaIdOrderByPeriodEndDesc(slaId).stream().map(mapper::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ComplianceRecordResponse> search(ComplianceFilter filter, Pageable pageable) {
        return PageResponse.from(recordRepository.findAll(toSpecification(filter), pageable), mapper::toRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public ComplianceSummaryResponse summary(ComplianceFilter filter) {
        List<SlaComplianceRecord> records = recordRepository.findAll(toSpecification(filter));
        long compliant = records.stream().filter(SlaComplianceRecord::isCompliant).count();
        BigDecimal pending = BigDecimal.ZERO;
        BigDecimal applied = BigDecimal.ZERO;
        for (SlaComplianceRecord record : records) {
            BigDecimal penalty = SlaMapper.penaltyAmount(record);
            if (penalty != null) {
                if (record.getPenaltyInvoice() != null) {
                    applied = applied.add(penalty);
                } else {
                    pending = pending.add(penalty);
                }
            }
        }
        BigDecimal rate = records.isEmpty() ? null
                : BigDecimal.valueOf(compliant).multiply(HUNDRED).divide(BigDecimal.valueOf(records.size()), 2,
                        RoundingMode.HALF_UP);
        return new ComplianceSummaryResponse(records.size(), compliant, records.size() - compliant, rate, pending, applied);
    }

    // ------------------------------------------------------------------ definición (HU-07-02)

    @Override
    @Transactional
    public ContractSlaResponse create(UUID contractId, ContractSlaCreateRequest request) {
        Contract contract = contractRepository.findWithDetailsById(contractId)
                .orElseThrow(() -> ResourceNotFoundException.of("Contrato", contractId));
        if (!EDITABLE.contains(contract.getStatus())) {
            throw new BusinessRuleException(INVALID_CONTRACT_STATUS,
                    "Solo se agregan SLA a contratos pendientes o activos.");
        }
        SlaMetric metric = metricRepository.findById(request.slaMetricId())
                .orElseThrow(() -> ResourceNotFoundException.of("Métrica de SLA", request.slaMetricId()));
        if (slaRepository.existsByContractIdAndSlaMetricId(contractId, metric.getId())) {
            throw new ConflictException(SLA_METRIC_DUPLICATE,
                    "El contrato ya tiene un SLA de " + metric.getName().toLowerCase() + ".");
        }
        validateThreshold(metric, request.thresholdValue());
        ContractSla sla = new ContractSla();
        sla.setContract(contract);
        sla.setSlaMetric(metric);
        sla.setThresholdValue(request.thresholdValue());
        sla.setMeasurementPeriod(request.measurementPeriod());
        sla.setPenaltyPct(request.penaltyPct());
        slaRepository.save(sla);
        auditService.record(AuditAction.CREATE, SLA_ENTITY, sla.getId(), null, snapshot(sla));
        return toResponse(sla);
    }

    @Override
    @Transactional
    public ContractSlaResponse update(UUID slaId, ContractSlaUpdateRequest request) {
        ContractSla sla = findSla(slaId);
        if (CLOSED.contains(sla.getContract().getStatus())) {
            throw new BusinessRuleException(INVALID_CONTRACT_STATUS, "El contrato ya está cerrado.");
        }
        if (recordRepository.existsByContractSlaId(slaId)) {
            throw new ConflictException(SLA_HAS_MEASUREMENTS,
                    "El SLA ya tiene mediciones; desactívalo y agrega uno nuevo si cambió el acuerdo.");
        }
        validateThreshold(sla.getSlaMetric(), request.thresholdValue());
        Map<String, Object> before = snapshot(sla);
        sla.setThresholdValue(request.thresholdValue());
        sla.setMeasurementPeriod(request.measurementPeriod());
        sla.setPenaltyPct(request.penaltyPct());
        auditService.record(AuditAction.UPDATE, SLA_ENTITY, slaId, before, snapshot(sla));
        return toResponse(sla);
    }

    @Override
    @Transactional
    public ContractSlaResponse setActive(UUID slaId, boolean active) {
        ContractSla sla = findSla(slaId);
        if (sla.isActive() != active) {
            sla.setActive(active);
            auditService.record(AuditAction.STATUS_CHANGE, SLA_ENTITY, slaId, values("active", !active),
                    values("active", active));
        }
        return toResponse(sla);
    }

    // ------------------------------------------------------------------ mediciones

    @Override
    @Transactional
    public ComplianceRecordResponse recordManual(UUID slaId, ComplianceRecordCreateRequest request) {
        ContractSla sla = findSla(slaId);
        Contract contract = sla.getContract();
        if (SlaCalculator.isAutomatic(sla.getSlaMetric().getCode())) {
            throw new BusinessRuleException(SLA_METRIC_AUTOMATIC,
                    sla.getSlaMetric().getName() + " se mide automáticamente cada día.");
        }
        if (!sla.isActive()) {
            throw new BusinessRuleException(SLA_INACTIVE, "El SLA está desactivado.");
        }
        if (contract.getStatus() == ContractStatus.PENDIENTE) {
            throw new BusinessRuleException(INVALID_CONTRACT_STATUS,
                    "El contrato aún no se entrega; no hay periodo que medir.");
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate lastDay = contract.getActualReturnDate() != null && contract.getActualReturnDate().isBefore(today)
                ? contract.getActualReturnDate() : today;
        if (request.periodEnd().isBefore(request.periodStart()) || request.periodStart().isBefore(contract.getStartDate())
                || request.periodEnd().isAfter(lastDay)) {
            throw new BusinessRuleException(INVALID_PERIOD, "El periodo debe estar dentro del contrato ("
                    + contract.getStartDate().format(DATE) + " al " + lastDay.format(DATE) + ") y no ser futuro.");
        }
        if (recordRepository.existsByContractSlaIdAndPeriodStartAndPeriodEnd(slaId, request.periodStart(),
                request.periodEnd())) {
            throw new ConflictException(SLA_MEASUREMENT_EXISTS, "Ya hay una medición para ese periodo.");
        }
        SlaComplianceRecord record = measure(sla, request.periodStart(), request.periodEnd(), request.measuredValue(),
                request.notes(), today);
        auditService.record(AuditAction.CREATE, RECORD_ENTITY, record.getId(), null,
                values("sla", slaId, "periodStart", record.getPeriodStart().toString(),
                        "periodEnd", record.getPeriodEnd().toString(), "measuredValue", record.getMeasuredValue(),
                        "compliant", record.isCompliant()));
        return mapper.toRecord(record);
    }

    @Override
    @Transactional
    public void deleteRecord(UUID recordId) {
        SlaComplianceRecord record = recordRepository.findWithDetailsById(recordId)
                .orElseThrow(() -> ResourceNotFoundException.of("Medición de SLA", recordId));
        if (SlaCalculator.isAutomatic(record.getContractSla().getSlaMetric().getCode())) {
            throw new BusinessRuleException(SLA_METRIC_AUTOMATIC, "Solo se eliminan mediciones manuales.");
        }
        if (record.getPenaltyInvoice() != null) {
            throw new ConflictException(SLA_PENALTY_APPLIED, "El descuento de esta medición ya se aplicó en la factura "
                    + record.getPenaltyInvoice().getInvoiceNumber() + ".");
        }
        auditService.record(AuditAction.DELETE, RECORD_ENTITY, recordId,
                values("sla", record.getContractSla().getId(), "periodStart", record.getPeriodStart().toString(),
                        "periodEnd", record.getPeriodEnd().toString(), "measuredValue", record.getMeasuredValue(),
                        "compliant", record.isCompliant()), null);
        // Sus alertas se eliminan en cascada (fk_alert_sla_compliance_record ON DELETE CASCADE).
        recordRepository.delete(record);
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("SLA_MEASUREMENT_DELETED", Instant.now(clock)));
    }

    @Override
    @Transactional
    public int measureDue(UUID slaId, LocalDate today) {
        ContractSla sla = slaRepository.findWithDetailsById(slaId).orElseThrow();
        Contract contract = sla.getContract();
        if (!sla.isActive() || !SlaCalculator.isAutomatic(sla.getSlaMetric().getCode())) {
            return 0;
        }
        LocalDate yesterday = today.minusDays(1);
        boolean closed = CLOSED.contains(contract.getStatus());
        LocalDate rangeEnd;
        if (closed) {
            // Cancelado sin entrega: no hubo servicio. Se mide al día siguiente de la devolución.
            if (contract.getActualReturnDate() == null || contract.getActualReturnDate().isAfter(yesterday)) {
                return 0;
            }
            rangeEnd = contract.getActualReturnDate();
        } else if (RUNNING.contains(contract.getStatus()) && sla.getMeasurementPeriod() != MeasurementPeriod.CONTRATO) {
            rangeEnd = yesterday;
        } else {
            return 0;
        }
        int created = 0;
        for (SlaPeriod period : SlaCalculator.periods(sla.getMeasurementPeriod(), contract.getStartDate(), rangeEnd)) {
            boolean periodClosed = closed || !period.calendarEnd().isAfter(yesterday);
            if (periodClosed && !recordRepository.existsByContractSlaIdAndPeriodStartAndPeriodEnd(slaId, period.start(),
                    period.end())) {
                measure(sla, period.start(), period.end(), automaticValue(sla, period, closed), null, today);
                created++;
            }
        }
        return created;
    }

    // ------------------------------------------------------------------ auxiliares

    /** Crea la medición, evalúa el cumplimiento (RN-07-02) y alerta si incumple (HU-07-05). */
    private SlaComplianceRecord measure(ContractSla sla, LocalDate start, LocalDate end, BigDecimal value, String notes,
            LocalDate today) {
        SlaComplianceRecord record = new SlaComplianceRecord();
        record.setContractSla(sla);
        record.setPeriodStart(start);
        record.setPeriodEnd(end);
        record.setMeasuredValue(value.setScale(2, RoundingMode.HALF_UP));
        record.setCompliant(sla.getSlaMetric().getComparisonOperator().evaluate(record.getMeasuredValue(),
                sla.getThresholdValue()));
        record.setNotes(notes);
        recordRepository.save(record);
        if (!record.isCompliant()) {
            raiseBreach(record, today);
        }
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("SLA_MEASURED", Instant.now(clock)));
        return record;
    }

    private void raiseBreach(SlaComplianceRecord record, LocalDate today) {
        ContractSla sla = record.getContractSla();
        Contract contract = sla.getContract();
        SlaMetric metric = sla.getSlaMetric();
        StringBuilder message = new StringBuilder()
                .append(metric.getName()).append(": ").append(format(record.getMeasuredValue(), metric))
                .append(" (acordado ").append(readableSymbol(metric)).append(' ')
                .append(format(sla.getThresholdValue(), metric)).append(") del ")
                .append(record.getPeriodStart().format(DATE)).append(" al ").append(record.getPeriodEnd().format(DATE))
                .append(", vehículo ").append(contract.getVehicle().getPlate()).append('.');
        BigDecimal penalty = SlaMapper.penaltyAmount(record);
        if (penalty != null) {
            message.append(' ');
            if (hasPeriodicInvoicesLeft(contract, today)) {
                message.append("Se descontará S/ ").append(penalty.toPlainString()).append(" en la siguiente factura.");
            } else {
                message.append("Penalidad de S/ ").append(penalty.toPlainString())
                        .append(" pendiente: no quedan facturas periódicas por emitir")
                        .append(RUNNING.contains(contract.getStatus()) ? " (se aplicará en la factura de cierre si la hay)" : "")
                        .append("; Finanzas debe gestionarla.");
            }
        }
        alertService.raise(new AlertRequest(AlertType.SLA_INCUMPLIDO, null,
                "SLA incumplido – " + contract.getContractNumber() + " · " + metric.getName(),
                message.toString(), AlertTarget.sla(record.getId()), record.getPeriodEnd()));
    }

    /** Quedan periodos por facturar después de hoy (la siguiente factura periódica llevará el descuento). */
    private static boolean hasPeriodicInvoicesLeft(Contract contract, LocalDate today) {
        return RUNNING.contains(contract.getStatus()) && contract.getBillingFrequency() != BillingFrequency.UNICA
                && BillingCalculator.periods(contract.getBillingFrequency(), contract.getStartDate(), contract.getEndDate())
                        .stream().anyMatch(p -> p.start().isAfter(today));
    }

    private BigDecimal automaticValue(ContractSla sla, SlaPeriod period, boolean closed) {
        Contract contract = sla.getContract();
        UUID vehicleId = contract.getVehicle().getId();
        if (SlaCalculator.MAINTENANCE_ON_TIME.equals(sla.getSlaMetric().getCode())) {
            List<MaintenanceRecord> scheduled = maintenanceRepository.findByVehicleIdAndStatusNotAndScheduledDateBetween(
                    vehicleId, MaintenanceStatus.CANCELADO, period.start(), period.end());
            ZoneId zone = clock.getZone();
            long onTime = scheduled.stream().filter(m -> m.getStartedAt() != null
                    && !LocalDate.ofInstant(m.getStartedAt(), zone).isAfter(m.getScheduledDate())).count();
            return SlaCalculator.onTimeRate(onTime, scheduled.size());
        }
        ZoneId zone = clock.getZone();
        Instant from = period.start().atStartOfDay(zone).toInstant();
        Instant to = period.end().plusDays(1).atStartOfDay(zone).toInstant();
        if (closed) {
            // Lo que pase después del acta de devolución (p. ej. pasar a mantenimiento) ya no es del cliente.
            Instant returnedAt = inspectionRepository.findByContractIdAndInspectionType(contract.getId(),
                    InspectionType.DEVOLUCION).map(VehicleInspection::getInspectedAt).orElse(null);
            if (returnedAt != null && returnedAt.isAfter(from) && returnedAt.isBefore(to)) {
                to = returnedAt;
            }
        }
        List<VehicleStatusHistory> changes = statusHistoryRepository
                .findByVehicleIdAndChangedAtGreaterThanAndChangedAtLessThanOrderByChangedAtAsc(vehicleId, from, to);
        var initial = statusHistoryRepository.findFirstByVehicleIdAndChangedAtLessThanEqualOrderByChangedAtDesc(vehicleId, from)
                .map(VehicleStatusHistory::getNewStatus)
                .orElseGet(() -> changes.isEmpty() || changes.getFirst().getPreviousStatus() == null
                        ? contract.getVehicle().getStatus() : changes.getFirst().getPreviousStatus());
        return SlaCalculator.availability(from, to, initial,
                changes.stream().map(h -> new StatusChange(h.getChangedAt(), h.getNewStatus())).toList());
    }

    /** RN-07-03: porcentajes entre 0 y 100; horas o minutos mayores que 0. */
    private static void validateThreshold(SlaMetric metric, BigDecimal threshold) {
        boolean percent = "%".equals(metric.getUnit());
        if (percent ? threshold.compareTo(HUNDRED) > 0 : threshold.signum() <= 0) {
            throw new BusinessRuleException(INVALID_THRESHOLD, percent
                    ? "El umbral en porcentaje debe estar entre 0 y 100."
                    : "El umbral en " + metric.getUnit() + " debe ser mayor que 0.");
        }
    }

    private ContractSla findSla(UUID slaId) {
        return slaRepository.findWithDetailsById(slaId).orElseThrow(() -> ResourceNotFoundException.of("SLA", slaId));
    }

    private ContractSlaResponse toResponse(ContractSla sla) {
        return mapper.toContractSla(sla, recordRepository.findByContractSlaIdOrderByPeriodEndDesc(sla.getId()));
    }

    private static Map<String, Object> snapshot(ContractSla sla) {
        return values("contract", sla.getContract().getContractNumber(), "metric", sla.getSlaMetric().getCode(),
                "threshold", sla.getThresholdValue(), "period", sla.getMeasurementPeriod(), "penaltyPct",
                sla.getPenaltyPct());
    }

    private static String readableSymbol(SlaMetric metric) {
        return switch (metric.getComparisonOperator()) {
            case GTE -> "≥";
            case LTE -> "≤";
            default -> metric.getComparisonOperator().symbol();
        };
    }

    private static String format(BigDecimal value, SlaMetric metric) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString() + ("%".equals(metric.getUnit()) ? " %" : " " + metric.getUnit());
    }

    private static Specification<SlaComplianceRecord> toSpecification(ComplianceFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            var sla = root.join("contractSla");
            var contract = sla.join("contract");
            if (filter.compliant() != null) {
                predicates.add(cb.equal(root.get("compliant"), filter.compliant()));
            }
            if (filter.metricCode() != null && !filter.metricCode().isBlank()) {
                predicates.add(cb.equal(sla.join("slaMetric").get("code"), filter.metricCode().trim()));
            }
            if (filter.clientId() != null) {
                predicates.add(cb.equal(contract.get("client").get("id"), filter.clientId()));
            }
            if (filter.contractId() != null) {
                predicates.add(cb.equal(contract.get("id"), filter.contractId()));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("periodEnd"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("periodEnd"), filter.to()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
