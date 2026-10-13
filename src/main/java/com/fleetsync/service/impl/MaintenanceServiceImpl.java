package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceCompleteRequest;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceFilter;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceSaveRequest;
import com.fleetsync.dto.response.MaintenanceResponses.MaintenanceResponse;
import com.fleetsync.dto.response.MaintenanceResponses.VehicleMaintenanceHistory;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.MaintenanceRecord;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.event.DashboardKpisChangedEvent;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.ContractMapper;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.MaintenanceService;
import com.fleetsync.service.VehicleStatusService;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MaintenanceServiceImpl implements MaintenanceService {

    private static final Set<AlertType> SCHEDULED_ALERT = EnumSet.of(AlertType.MANTENIMIENTO_PROGRAMADO);
    /** Contratos que comprometen el vehículo en una fecha (advertencia de HU-05-01). */
    private static final Set<ContractStatus> COMMITTED = EnumSet.of(ContractStatus.PENDIENTE, ContractStatus.ACTIVO,
            ContractStatus.VENCIDO);
    private static final String ENTITY = "maintenance_record";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final MaintenanceRecordRepository maintenanceRepository;
    private final VehicleRepository vehicleRepository;
    private final ContractRepository contractRepository;
    private final UserAccountRepository userRepository;
    private final VehicleStatusService vehicleStatusService;
    private final AlertService alertService;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    // ------------------------------------------------------------------ consulta

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MaintenanceResponse> list(MaintenanceFilter filter, Pageable pageable) {
        return PageResponse.from(maintenanceRepository.findAll(toSpecification(filter), pageable), MaintenanceServiceImpl::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public MaintenanceResponse get(UUID id) {
        return toResponse(find(id));
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleMaintenanceHistory vehicleHistory(UUID vehicleId) {
        if (!vehicleRepository.existsById(vehicleId)) {
            throw ResourceNotFoundException.of("Vehículo", vehicleId);
        }
        List<MaintenanceRecord> records = maintenanceRepository.findByVehicleIdOrderByScheduledDateDesc(vehicleId);
        List<MaintenanceRecord> completed = records.stream().filter(r -> r.getStatus() == MaintenanceStatus.COMPLETADO).toList();
        BigDecimal total = completed.stream().map(r -> r.getCost() != null ? r.getCost() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new VehicleMaintenanceHistory(vehicleId, total, completed.size(),
                records.stream().map(MaintenanceServiceImpl::toResponse).toList());
    }

    // ------------------------------------------------------------------ programación

    @Override
    @Transactional
    public MaintenanceResponse schedule(MaintenanceSaveRequest request) {
        Vehicle vehicle = vehicleRepository.findById(request.vehicleId())
                .filter(Vehicle::isActive)
                .orElseThrow(() -> ResourceNotFoundException.of("Vehículo", request.vehicleId()));
        validateSchedule(vehicle, request);
        MaintenanceRecord record = new MaintenanceRecord();
        record.setVehicle(vehicle);
        record.setStatus(MaintenanceStatus.PROGRAMADO);
        record.setCreatedBy(userRepository.getReferenceById(currentUserProvider.currentUserId()));
        apply(record, request);
        maintenanceRepository.save(record);
        auditService.record(AuditAction.CREATE, ENTITY, record.getId(), null, snapshot(record));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("MAINTENANCE_SCHEDULED", Instant.now(clock)));
        return get(record.getId());
    }

    @Override
    @Transactional
    public MaintenanceResponse update(UUID id, MaintenanceSaveRequest request) {
        MaintenanceRecord record = find(id);
        requireStatus(record, EnumSet.of(MaintenanceStatus.PROGRAMADO), "Solo se editan mantenimientos programados.");
        if (!record.getVehicle().getId().equals(request.vehicleId())) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION,
                    "El vehículo de un mantenimiento no se cambia; cancélalo y programa otro.");
        }
        validateSchedule(record.getVehicle(), request);
        Map<String, Object> before = snapshot(record);
        apply(record, request);
        auditService.record(AuditAction.UPDATE, ENTITY, id, before, snapshot(record));
        return reload(id);
    }

    // ------------------------------------------------------------------ transiciones

    @Override
    @Transactional
    public MaintenanceResponse start(UUID id, Integer mileageKm) {
        MaintenanceRecord record = find(id);
        requireStatus(record, EnumSet.of(MaintenanceStatus.PROGRAMADO), "Solo se inician mantenimientos programados.");
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(record.getVehicle().getId()).orElseThrow();
        if (vehicle.getStatus() == VehicleStatus.ALQUILADO) {
            throw new BusinessRuleException(VEHICLE_RENTED,
                    "El vehículo " + vehicle.getPlate() + " está alquilado; regístralo como devuelto antes de iniciar el mantenimiento.");
        }
        if (contractRepository.existsByVehicleIdAndStatusIn(vehicle.getId(), EnumSet.of(ContractStatus.PENDIENTE))) {
            throw new BusinessRuleException(VEHICLE_HAS_PENDING_CONTRACT,
                    "El vehículo " + vehicle.getPlate() + " tiene una solicitud pendiente; resuélvela antes de iniciar.");
        }
        record.setStatus(MaintenanceStatus.EN_PROCESO);
        record.setStartedAt(Instant.now(clock));
        record.setMileageKm(mileageKm != null ? mileageKm : vehicle.getMileageKm());
        vehicleStatusService.changeStatus(vehicle, VehicleStatus.MANTENIMIENTO,
                "Inicio de mantenimiento " + record.getMaintenanceType().name().toLowerCase(Locale.ROOT), actor());
        alertService.resolveAutomatically(SCHEDULED_ALERT, AlertTarget.maintenance(id));
        auditService.record(AuditAction.STATUS_CHANGE, ENTITY, id, values("status", MaintenanceStatus.PROGRAMADO),
                values("status", MaintenanceStatus.EN_PROCESO, "mileageKm", record.getMileageKm()));
        return reload(id);
    }

    @Override
    @Transactional
    public MaintenanceResponse complete(UUID id, MaintenanceCompleteRequest request) {
        MaintenanceRecord record = find(id);
        requireStatus(record, EnumSet.of(MaintenanceStatus.EN_PROCESO), "Solo se completan mantenimientos en proceso.");
        if (request.leaveOutOfService() && (request.outOfServiceReason() == null || request.outOfServiceReason().isBlank())) {
            throw new BusinessRuleException(OUT_OF_SERVICE_REASON_REQUIRED,
                    "Indica el motivo para dejar el vehículo fuera de servicio.");
        }
        record.setStatus(MaintenanceStatus.COMPLETADO);
        record.setCompletedAt(Instant.now(clock));
        record.setCost(request.cost());
        if (request.mileageKm() != null) {
            record.setMileageKm(request.mileageKm());
        }
        record.setNextServiceKm(request.nextServiceKm());
        if (request.notes() != null && !request.notes().isBlank()) {
            record.setDescription(appendNote(record.getDescription(), request.notes().trim()));
        }
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(record.getVehicle().getId()).orElseThrow();
        // RN de HU-05-03: el kilometraje del vehículo solo aumenta.
        if (record.getMileageKm() != null && record.getMileageKm() > vehicle.getMileageKm()) {
            vehicle.setMileageKm(record.getMileageKm());
        }
        releaseVehicle(record, vehicle, request.leaveOutOfService() ? request.outOfServiceReason().trim() : null);
        auditService.record(AuditAction.STATUS_CHANGE, ENTITY, id, values("status", MaintenanceStatus.EN_PROCESO),
                values("status", MaintenanceStatus.COMPLETADO, "cost", request.cost(), "mileageKm", record.getMileageKm()));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("MAINTENANCE_CHANGED", Instant.now(clock)));
        return reload(id);
    }

    @Override
    @Transactional
    public MaintenanceResponse cancel(UUID id, String reason) {
        MaintenanceRecord record = find(id);
        requireStatus(record, EnumSet.of(MaintenanceStatus.PROGRAMADO, MaintenanceStatus.EN_PROCESO),
                "Este mantenimiento ya está cerrado.");
        MaintenanceStatus previous = record.getStatus();
        record.setStatus(MaintenanceStatus.CANCELADO);
        record.setDescription(appendNote(record.getDescription(), "Cancelado: " + reason));
        if (previous == MaintenanceStatus.EN_PROCESO) {
            releaseVehicle(record, vehicleRepository.findByIdForUpdate(record.getVehicle().getId()).orElseThrow(), null);
        }
        alertService.resolveAutomatically(SCHEDULED_ALERT, AlertTarget.maintenance(id));
        auditService.record(AuditAction.STATUS_CHANGE, ENTITY, id, values("status", previous),
                values("status", MaintenanceStatus.CANCELADO, "reason", reason));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("MAINTENANCE_CHANGED", Instant.now(clock)));
        return reload(id);
    }

    @Override
    @Transactional
    public boolean remind(UUID id, LocalDate today) {
        MaintenanceRecord record = find(id);
        if (record.getStatus() != MaintenanceStatus.PROGRAMADO) {
            return false;
        }
        Vehicle vehicle = record.getVehicle();
        return alertService.raise(new AlertRequest(AlertType.MANTENIMIENTO_PROGRAMADO, null,
                "Mantenimiento de " + vehicle.getPlate() + " el " + record.getScheduledDate().format(DATE),
                "Mantenimiento " + record.getMaintenanceType().name().toLowerCase(Locale.ROOT) + " de "
                        + ContractMapper.vehicleName(vehicle)
                        + (record.getWorkshopName() != null ? " en " + record.getWorkshopName() : "") + ".",
                AlertTarget.maintenance(id), record.getScheduledDate())).isPresent();
    }

    // ------------------------------------------------------------------ reglas

    /**
     * Fecha ≥ hoy y advertencia si cae en un contrato del vehículo (HU-05-01): no bloquea,
     * pero exige que el operador lo confirme con {@code confirmOverlap}.
     */
    private void validateSchedule(Vehicle vehicle, MaintenanceSaveRequest request) {
        if (request.scheduledDate().isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException(INVALID_SCHEDULED_DATE, "La fecha programada no puede ser anterior a hoy.");
        }
        if (!request.overlapConfirmed()) {
            contractRepository.findFirstByVehicleIdAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                    vehicle.getId(), COMMITTED, request.scheduledDate(), request.scheduledDate())
                    .ifPresent(contract -> {
                        throw new ConflictException(MAINTENANCE_OVERLAPS_CONTRACT,
                                "La fecha cae dentro del contrato " + contract.getContractNumber() + " ("
                                        + contract.getStartDate().format(DATE) + " al " + contract.getEndDate().format(DATE)
                                        + "). Confirma si deseas programarlo igual.");
                    });
        }
    }

    /** Si no quedan otros mantenimientos EN_PROCESO, el vehículo vuelve a DISPONIBLE (o FUERA_DE_SERVICIO). */
    private void releaseVehicle(MaintenanceRecord record, Vehicle vehicle, String outOfServiceReason) {
        if (outOfServiceReason != null) {
            vehicleStatusService.changeStatus(vehicle, VehicleStatus.FUERA_DE_SERVICIO, outOfServiceReason, actor());
            return;
        }
        boolean othersInProgress = maintenanceRepository.existsByVehicleIdAndStatusAndIdNot(vehicle.getId(),
                MaintenanceStatus.EN_PROCESO, record.getId());
        if (!othersInProgress && vehicle.getStatus() == VehicleStatus.MANTENIMIENTO) {
            vehicleStatusService.changeStatus(vehicle, VehicleStatus.DISPONIBLE, "Fin de mantenimiento", actor());
        }
    }

    private static void requireStatus(MaintenanceRecord record, Set<MaintenanceStatus> allowed, String message) {
        if (!allowed.contains(record.getStatus())) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION, message);
        }
    }

    private static void apply(MaintenanceRecord record, MaintenanceSaveRequest request) {
        record.setMaintenanceType(request.maintenanceType());
        record.setScheduledDate(request.scheduledDate());
        record.setWorkshopName(blankToNull(request.workshopName()));
        record.setDescription(blankToNull(request.description()));
        record.setNextServiceKm(request.nextServiceKm());
    }

    private MaintenanceRecord find(UUID id) {
        return maintenanceRepository.findWithDetailsById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Mantenimiento", id));
    }

    private MaintenanceResponse reload(UUID id) {
        maintenanceRepository.flush();
        return get(id);
    }

    private UUID actor() {
        return currentUserProvider.currentUserId();
    }

    private static MaintenanceResponse toResponse(MaintenanceRecord record) {
        Vehicle vehicle = record.getVehicle();
        return new MaintenanceResponse(
                record.getId(),
                vehicle.getId(),
                vehicle.getPlate(),
                ContractMapper.vehicleName(vehicle),
                vehicle.getStatus(),
                record.getMaintenanceType(),
                record.getStatus(),
                record.getScheduledDate(),
                record.getStartedAt(),
                record.getCompletedAt(),
                record.getMileageKm(),
                record.getNextServiceKm(),
                record.getWorkshopName(),
                record.getCost(),
                record.getDescription(),
                record.getCreatedBy() != null ? record.getCreatedBy().getFullName() : null,
                record.getCreatedAt());
    }

    private static Map<String, Object> snapshot(MaintenanceRecord record) {
        return values("type", record.getMaintenanceType(), "scheduledDate", record.getScheduledDate().toString(),
                "workshop", record.getWorkshopName(), "nextServiceKm", record.getNextServiceKm());
    }

    private static Specification<MaintenanceRecord> toSpecification(MaintenanceFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.vehicleId() != null) {
                predicates.add(cb.equal(root.get("vehicle").get("id"), filter.vehicleId()));
            }
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.type() != null) {
                predicates.add(cb.equal(root.get("maintenanceType"), filter.type()));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("scheduledDate"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("scheduledDate"), filter.to()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String appendNote(String description, String note) {
        String combined = description == null || description.isBlank() ? note : description + " | " + note;
        return combined.length() <= 500 ? combined : combined.substring(combined.length() - 500);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
