package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.ContractRequests.CancelRequest;
import com.fleetsync.dto.request.ContractRequests.ContractConditions;
import com.fleetsync.dto.request.ContractRequests.ContractCreateRequest;
import com.fleetsync.dto.request.ContractRequests.ContractFilter;
import com.fleetsync.dto.request.ContractRequests.ContractQuoteRequest;
import com.fleetsync.dto.request.ContractRequests.ContractUpdateRequest;
import com.fleetsync.dto.request.ContractRequests.DeliveryRequest;
import com.fleetsync.dto.request.ContractRequests.RentalRequestCreate;
import com.fleetsync.dto.request.ContractRequests.ReturnRequest;
import com.fleetsync.dto.response.ContractResponses.ChargeLine;
import com.fleetsync.dto.response.ContractResponses.ClientDashboardResponse;
import com.fleetsync.dto.response.ContractResponses.ContractQuoteResponse;
import com.fleetsync.dto.response.ContractResponses.ContractResponse;
import com.fleetsync.dto.response.ContractResponses.ContractSummaryResponse;
import com.fleetsync.dto.response.ContractResponses.InspectionResponse;
import com.fleetsync.dto.response.ContractResponses.NextPayment;
import com.fleetsync.dto.response.ContractResponses.ReturnPreviewResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleInspection;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.InspectionType;
import com.fleetsync.entity.enums.InvoiceItemType;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.event.DashboardKpisChangedEvent;
import com.fleetsync.exception.BadRequestException;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.ContractMapper;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleInspectionRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.projection.InvoiceBalance;
import com.fleetsync.security.ClientScope;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.security.UserPrincipal;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.ClientEligibilityService;
import com.fleetsync.service.ContractService;
import com.fleetsync.service.InvoiceService;
import com.fleetsync.service.SequenceService;
import com.fleetsync.service.SequenceService.BusinessSequence;
import com.fleetsync.service.VehicleStatusService;
import com.fleetsync.service.billing.BillingCalculator;
import com.fleetsync.service.billing.BillingCalculator.Charge;
import com.fleetsync.service.cache.RentalCatalogCache;
import com.fleetsync.service.pdf.ContractPdfRenderer;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ContractServiceImpl implements ContractService {

    /** Contratos que comprometen el vehículo (RN-06-03). */
    private static final Set<ContractStatus> OPEN = EnumSet.of(ContractStatus.PENDIENTE, ContractStatus.ACTIVO,
            ContractStatus.VENCIDO);
    private static final Set<ContractStatus> RUNNING = EnumSet.of(ContractStatus.ACTIVO, ContractStatus.VENCIDO);
    private static final Set<AlertType> CONTRACT_ALERTS = EnumSet.of(AlertType.CONTRATO_POR_VENCER, AlertType.CONTRATO_VENCIDO);
    private static final Set<AlertType> REQUEST_ALERTS = EnumSet.of(AlertType.SOLICITUD_NUEVA);
    private static final int MAX_DAYS = 365;
    private static final String CONTRACT_ENTITY = "contract";
    private static final String EXPIRED_REASON = "Solicitud expirada sin entrega";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ContractRepository contractRepository;
    private final VehicleRepository vehicleRepository;
    private final ClientRepository clientRepository;
    private final UserAccountRepository userRepository;
    private final VehicleInspectionRepository inspectionRepository;
    private final InvoiceRepository invoiceRepository;
    private final ClientEligibilityService eligibilityService;
    private final VehicleStatusService vehicleStatusService;
    private final InvoiceService invoiceService;
    private final SequenceService sequenceService;
    private final AlertService alertService;
    private final AuditService auditService;
    private final ClientScope clientScope;
    private final CurrentUserProvider currentUserProvider;
    private final RentalCatalogCache rentalCatalogCache;
    private final ApplicationEventPublisher eventPublisher;
    private final ContractPdfRenderer pdfRenderer;
    private final ContractMapper mapper;
    private final Clock clock;

    // ------------------------------------------------------------------ consulta

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ContractSummaryResponse> list(ContractFilter filter, Pageable pageable) {
        ContractFilter scoped = clientScope.restrictedClientId()
                .map(clientId -> new ContractFilter(filter.q(), filter.status(), clientId, filter.vehicleId(),
                        filter.from(), filter.to(), filter.pendingApproval()))
                .orElse(filter);
        Page<Contract> page = contractRepository.findAll(toSpecification(scoped), pageable);
        Map<UUID, BigDecimal> balances = balancesByContract(page.getContent().stream().map(Contract::getId).toList());
        return PageResponse.from(page, c -> mapper.toSummary(c, balances.getOrDefault(c.getId(), BigDecimal.ZERO)));
    }

    @Override
    @Transactional(readOnly = true)
    public ContractResponse get(UUID id) {
        return toResponse(findAccessible(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<InspectionResponse> inspections(UUID id) {
        findAccessible(id);
        return inspectionRepository.findByContractIdOrderByInspectedAtAsc(id).stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] pdf(UUID id) {
        Contract contract = findAccessible(id);
        return pdfRenderer.render(contract, inspectionRepository.findByContractIdOrderByInspectedAtAsc(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ClientDashboardResponse myDashboard() {
        UUID clientId = clientScope.restrictedClientId()
                .orElseThrow(() -> new ResourceNotFoundException("El inicio del portal es solo para clientes."));
        List<Contract> contracts = contractRepository.findByClientIdOrderByStartDateDesc(clientId);
        List<Contract> current = contracts.stream().filter(c -> OPEN.contains(c.getStatus())).toList();
        List<InvoiceBalance> invoices = invoiceRepository.findBalancesByContractIds(
                contracts.stream().map(Contract::getId).toList());
        Map<UUID, BigDecimal> balances = sumBalances(invoices);
        LocalDate today = LocalDate.now(clock);
        NextPayment next = invoices.stream()
                .filter(i -> i.status() != InvoiceStatus.ANULADA && i.balanceDue().signum() > 0)
                .min(Comparator.comparing(InvoiceBalance::dueDate))
                .map(i -> new NextPayment(i.invoiceId(), i.invoiceNumber(), i.balanceDue(), i.dueDate(), i.isOverdue(today)))
                .orElse(null);
        return new ClientDashboardResponse(
                (int) current.stream().filter(c -> RUNNING.contains(c.getStatus())).count(),
                current.size(),
                (int) current.stream().filter(c -> c.getStatus() == ContractStatus.PENDIENTE).count(),
                next,
                current.stream().map(c -> mapper.toSummary(c, balances.getOrDefault(c.getId(), BigDecimal.ZERO))).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public ContractQuoteResponse quote(ContractQuoteRequest request) {
        validateDates(request.startDate(), request.endDate());
        Vehicle vehicle = vehicleRepository.findById(request.vehicleId())
                .filter(Vehicle::isActive)
                .orElseThrow(() -> ResourceNotFoundException.of("Vehículo", request.vehicleId()));
        return new ContractQuoteResponse(vehicle.getId(), request.startDate(), request.endDate(),
                BillingCalculator.rentalDays(request.startDate(), request.endDate()), vehicle.getDailyRate(),
                BillingCalculator.rentalTotal(vehicle.getDailyRate(), request.startDate(), request.endDate()),
                BillingCalculator.defaultFrequency(request.startDate(), request.endDate()));
    }

    // ------------------------------------------------------------------ alta y aprobación

    @Override
    @Transactional
    public ContractResponse request(RentalRequestCreate request) {
        UUID clientId = clientScope.restrictedClientId()
                .orElseThrow(() -> new ResourceNotFoundException("Solo un cliente puede solicitar un alquiler."));
        validateDates(request.startDate(), request.endDate());
        eligibilityService.requireEligible(clientId, request.endDate());
        Vehicle vehicle = lockAvailableVehicle(request.vehicleId(), request.endDate());

        Contract contract = newContract(clientRepository.getReferenceById(clientId), vehicle, request.startDate(),
                request.endDate(), null, request.notes());
        contractRepository.save(contract);
        auditService.record(AuditAction.CREATE, CONTRACT_ENTITY, contract.getId(), null, snapshot(contract));
        alertService.raise(new AlertRequest(AlertType.SOLICITUD_NUEVA, null,
                "Nueva solicitud " + contract.getContractNumber() + " – " + vehicle.getPlate(),
                clientRepository.findById(clientId).map(Client::getFullName).orElse("Un cliente") + " solicita el "
                        + vehicle.getPlate() + " del " + request.startDate().format(DATE) + " al "
                        + request.endDate().format(DATE) + ".",
                AlertTarget.contract(contract.getId()), LocalDate.now(clock)));
        rentalCatalogCache.invalidateAfterCommit();
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("REQUEST_CHANGED", Instant.now(clock)));
        return reload(contract.getId());
    }

    @Override
    @Transactional
    public ContractResponse create(ContractCreateRequest request) {
        validateDates(request.startDate(), request.endDate());
        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> ResourceNotFoundException.of("Cliente", request.clientId()));
        eligibilityService.requireEligible(client.getId(), request.endDate());
        Vehicle vehicle = lockAvailableVehicle(request.vehicleId(), request.endDate());

        Contract contract = newContract(client, vehicle, request.startDate(), request.endDate(), request.conditions(),
                request.notes());
        // HU-06-02: el personal crea el contrato ya aprobado.
        contract.setApprovedAt(Instant.now(clock));
        contract.setApprovedBy(userRepository.getReferenceById(currentUserProvider.currentUserId()));
        contractRepository.save(contract);
        auditService.record(AuditAction.CREATE, CONTRACT_ENTITY, contract.getId(), null, snapshot(contract));
        rentalCatalogCache.invalidateAfterCommit();
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("REQUEST_CHANGED", Instant.now(clock)));
        return reload(contract.getId());
    }

    @Override
    @Transactional
    public ContractResponse update(UUID id, ContractUpdateRequest request) {
        Contract contract = findForUpdate(id);
        if (request.conditions() != null) {
            if (contract.getStatus() != ContractStatus.PENDIENTE) {
                throw new BusinessRuleException(CONDITIONS_LOCKED,
                        "Las condiciones solo se cambian mientras el contrato está pendiente de entrega.");
            }
            applyConditions(contract, request.conditions());
        }
        String before = contract.getNotes();
        contract.setNotes(blankToNull(request.notes()));
        auditService.record(AuditAction.UPDATE, CONTRACT_ENTITY, id, values("notes", before), snapshot(contract));
        return reload(id);
    }

    @Override
    @Transactional
    public ContractResponse approve(UUID id, ContractConditions conditions) {
        Contract contract = findForUpdate(id);
        if (contract.getStatus() != ContractStatus.PENDIENTE || contract.getApprovedAt() != null) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION,
                    "Solo se aprueban solicitudes pendientes que aún no fueron aprobadas.");
        }
        // El cliente pudo volverse moroso o quedar bloqueado desde que solicitó (HU-06-03).
        eligibilityService.requireEligible(contract.getClient().getId(), contract.getEndDate());
        if (conditions != null) {
            applyConditions(contract, conditions);
        }
        contract.setApprovedAt(Instant.now(clock));
        contract.setApprovedBy(userRepository.getReferenceById(currentUserProvider.currentUserId()));
        auditService.record(AuditAction.STATUS_CHANGE, CONTRACT_ENTITY, id, values("approved", false),
                values("approved", true, "billingFrequency", contract.getBillingFrequency(),
                        "depositAmount", contract.getDepositAmount()));
        alertService.resolveAutomatically(REQUEST_ALERTS, AlertTarget.contract(id));
        alertService.raise(new AlertRequest(AlertType.SOLICITUD_APROBADA, null,
                "Solicitud " + contract.getContractNumber() + " aprobada",
                "Tu alquiler del " + contract.getVehicle().getPlate() + " fue aprobado. Recógelo desde el "
                        + contract.getStartDate().format(DATE) + ".",
                AlertTarget.contract(id), LocalDate.now(clock)));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("REQUEST_CHANGED", Instant.now(clock)));
        return reload(id);
    }

    @Override
    @Transactional
    public ContractResponse reject(UUID id, String reason) {
        Contract contract = findForUpdate(id);
        if (contract.getStatus() != ContractStatus.PENDIENTE) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION, "Solo se rechazan solicitudes pendientes.");
        }
        cancelPending(contract, reason);
        alertService.raise(new AlertRequest(AlertType.SOLICITUD_RECHAZADA, null,
                "Solicitud " + contract.getContractNumber() + " rechazada",
                "Tu solicitud del " + contract.getVehicle().getPlate() + " no fue aprobada: " + reason,
                AlertTarget.contract(id), LocalDate.now(clock)));
        return reload(id);
    }

    // ------------------------------------------------------------------ entrega y devolución

    @Override
    @Transactional
    public ContractResponse deliver(UUID id, DeliveryRequest request) {
        Contract contract = findForUpdate(id);
        if (contract.getStatus() != ContractStatus.PENDIENTE) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION, "Solo se entregan contratos pendientes.");
        }
        if (contract.getApprovedAt() == null) {
            throw new BusinessRuleException(CONTRACT_NOT_APPROVED, "Aprueba la solicitud antes de entregar el vehículo.");
        }
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(contract.getStartDate().minusDays(1)) || today.isAfter(contract.getEndDate())) {
            throw new BusinessRuleException(DELIVERY_OUT_OF_WINDOW,
                    "La entrega se registra desde un día antes del inicio hasta el fin del contrato.");
        }
        eligibilityService.requireEligible(contract.getClient().getId(), contract.getEndDate());
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(contract.getVehicle().getId()).orElseThrow();
        if (!vehicle.isActive() || vehicle.getStatus() != VehicleStatus.DISPONIBLE) {
            throw new ConflictException(VEHICLE_NOT_AVAILABLE,
                    "El vehículo " + vehicle.getPlate() + " no está disponible para entregarse.");
        }
        requireValidDocuments(vehicle, contract.getEndDate());
        if (request.mileageKm() < vehicle.getMileageKm()) {
            throw new BusinessRuleException(INVALID_MILEAGE,
                    "El kilometraje de entrega no puede ser menor al registrado (" + vehicle.getMileageKm() + " km).");
        }

        UUID actorId = currentUserProvider.currentUserId();
        saveInspection(contract, InspectionType.ENTREGA, request.mileageKm(), request.fuelLevelPct(),
                request.exteriorCondition(), request.interiorCondition(), request.hasDamages(),
                request.damagesDescription(), actorId);
        contract.setStatus(ContractStatus.ACTIVO);
        vehicle.setMileageKm(request.mileageKm());
        vehicleStatusService.changeStatus(vehicle, VehicleStatus.ALQUILADO,
                "Entrega del contrato " + contract.getContractNumber(), actorId);
        invoiceService.issueInitialInvoice(contract);
        auditService.record(AuditAction.STATUS_CHANGE, CONTRACT_ENTITY, id, values("status", ContractStatus.PENDIENTE),
                values("status", ContractStatus.ACTIVO, "mileageKm", request.mileageKm()));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("CONTRACT_DELIVERED", Instant.now(clock)));
        return reload(id);
    }

    @Override
    @Transactional(readOnly = true)
    public ReturnPreviewResponse previewReturn(UUID id, ReturnRequest request) {
        Contract contract = contractRepository.findWithDetailsById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Contrato", id));
        int deliveryKm = deliveryMileage(contract);
        LocalDate returnDate = returnDate(contract, request.actualReturnDate());
        List<Charge> charges = closingCharges(contract, deliveryKm, request, returnDate);
        BigDecimal total = charges.stream().map(Charge::grossAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ReturnPreviewResponse(Math.max(0, request.mileageKm() - deliveryKm), contract.getMileageLimitKm(),
                lateDays(contract, returnDate),
                charges.stream().map(c -> new ChargeLine(c.type(), c.description(), c.quantity(), c.unitPriceWithTax(),
                        c.grossAmount())).toList(),
                total);
    }

    @Override
    @Transactional
    public ContractResponse returnVehicle(UUID id, ReturnRequest request) {
        Contract contract = findForUpdate(id);
        if (!RUNNING.contains(contract.getStatus())) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION,
                    "Solo se reciben vehículos de contratos activos o vencidos.");
        }
        close(contract, request, ContractStatus.COMPLETADO, null);
        return reload(id);
    }

    @Override
    @Transactional
    public ContractResponse cancel(UUID id, CancelRequest request) {
        UserPrincipal user = currentUserProvider.get();
        Contract contract = findForUpdate(id);
        if (user.role() == RoleCode.CLIENTE || !user.permissions().contains("contract.cancel")) {
            // Un cliente solo cancela su propia solicitud pendiente (HU-06-06).
            clientScope.requireAccess(contract.getClient().getId(), "Contrato", id);
            if (contract.getStatus() != ContractStatus.PENDIENTE) {
                throw new BusinessRuleException(INVALID_STATUS_TRANSITION,
                        "Solo puedes cancelar solicitudes que aún no fueron entregadas.");
            }
        }
        switch (contract.getStatus()) {
            case PENDIENTE -> cancelPending(contract, request.reason());
            case ACTIVO -> {
                if (request.returnInspection() == null) {
                    throw new BadRequestException(RETURN_INSPECTION_REQUIRED,
                            "Para terminar un contrato activo registra el acta de devolución.");
                }
                close(contract, request.returnInspection(), ContractStatus.CANCELADO, request.reason());
            }
            default -> throw new BusinessRuleException(INVALID_STATUS_TRANSITION,
                    "Un contrato " + contract.getStatus().name().toLowerCase(Locale.ROOT) + " no se puede cancelar.");
        }
        return reload(id);
    }

    // ------------------------------------------------------------------ jobs

    @Override
    @Transactional
    public boolean markExpired(UUID contractId, LocalDate today) {
        Contract contract = contractRepository.findWithDetailsById(contractId).orElseThrow();
        if (contract.getStatus() != ContractStatus.ACTIVO || !contract.getEndDate().isBefore(today)) {
            return false;
        }
        contract.setStatus(ContractStatus.VENCIDO);
        auditService.record(AuditAction.STATUS_CHANGE, CONTRACT_ENTITY, contractId, values("status", ContractStatus.ACTIVO),
                values("status", ContractStatus.VENCIDO));
        alertService.raise(new AlertRequest(AlertType.CONTRATO_VENCIDO, null,
                "Contrato " + contract.getContractNumber() + " vencido – " + contract.getVehicle().getPlate(),
                contract.getClient().getFullName() + " debía devolver el vehículo el "
                        + contract.getEndDate().format(DATE) + ".",
                AlertTarget.contract(contractId), contract.getEndDate()));
        return true;
    }

    @Override
    @Transactional
    public boolean expireRequest(UUID contractId, LocalDate today) {
        Contract contract = contractRepository.findWithDetailsById(contractId).orElseThrow();
        if (contract.getStatus() != ContractStatus.PENDIENTE || !contract.getStartDate().isBefore(today)) {
            return false;
        }
        cancelPending(contract, EXPIRED_REASON);
        alertService.raise(new AlertRequest(AlertType.SOLICITUD_EXPIRADA, null,
                "Solicitud " + contract.getContractNumber() + " expirada",
                "La solicitud del " + contract.getVehicle().getPlate() + " se canceló porque no se entregó antes del "
                        + contract.getStartDate().format(DATE) + ".",
                AlertTarget.contract(contractId), contract.getStartDate()));
        return true;
    }

    @Override
    @Transactional
    public boolean remindExpiry(UUID contractId) {
        Contract contract = contractRepository.findWithDetailsById(contractId).orElseThrow();
        if (contract.getStatus() != ContractStatus.ACTIVO) {
            return false;
        }
        return alertService.raise(new AlertRequest(AlertType.CONTRATO_POR_VENCER, null,
                "Contrato " + contract.getContractNumber() + " vence el " + contract.getEndDate().format(DATE),
                "Coordina la devolución del " + contract.getVehicle().getPlate() + " con "
                        + contract.getClient().getFullName() + ".",
                AlertTarget.contract(contractId), contract.getEndDate())).isPresent();
    }

    // ------------------------------------------------------------------ reglas

    /** RN-06-02. */
    private void validateDates(LocalDate start, LocalDate end) {
        LocalDate today = LocalDate.now(clock);
        if (start.isBefore(today)) {
            throw new BusinessRuleException(INVALID_CONTRACT_DATES, "La fecha de inicio no puede ser anterior a hoy.");
        }
        if (end.isBefore(start)) {
            throw new BusinessRuleException(INVALID_CONTRACT_DATES, "La fecha de fin debe ser igual o posterior al inicio.");
        }
        if (BillingCalculator.rentalDays(start, end) > MAX_DAYS) {
            throw new BusinessRuleException(INVALID_CONTRACT_DATES, "Un contrato dura como máximo 365 días.");
        }
    }

    /**
     * RN-06-03 con la fila del vehículo bloqueada: dos solicitudes simultáneas del
     * mismo vehículo se serializan y la segunda ve el contrato de la primera.
     */
    private Vehicle lockAvailableVehicle(UUID vehicleId, LocalDate endDate) {
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> ResourceNotFoundException.of("Vehículo", vehicleId));
        if (!vehicle.isActive() || vehicle.getStatus() != VehicleStatus.DISPONIBLE
                || contractRepository.existsByVehicleIdAndStatusIn(vehicleId, OPEN)) {
            throw new ConflictException(VEHICLE_NOT_AVAILABLE,
                    "El vehículo " + vehicle.getPlate() + " ya no está disponible para esas fechas.");
        }
        requireValidDocuments(vehicle, endDate);
        return vehicle;
    }

    /** SOAT y revisión técnica vigentes hasta el fin (si están registrados). */
    private static void requireValidDocuments(Vehicle vehicle, LocalDate endDate) {
        boolean soatExpired = vehicle.getSoatExpiry() != null && vehicle.getSoatExpiry().isBefore(endDate);
        boolean reviewExpired = vehicle.getTechnicalReviewExpiry() != null
                && vehicle.getTechnicalReviewExpiry().isBefore(endDate);
        if (soatExpired || reviewExpired) {
            throw new BusinessRuleException(VEHICLE_DOCUMENTS_EXPIRED,
                    "El " + (soatExpired ? "SOAT" : "certificado de revisión técnica") + " de " + vehicle.getPlate()
                            + " vence antes del fin del alquiler.");
        }
    }

    private Contract newContract(Client client, Vehicle vehicle, LocalDate start, LocalDate end,
            ContractConditions conditions, String notes) {
        Contract contract = new Contract();
        contract.setContractNumber(String.format("CTR-%d-%06d", LocalDate.now(clock).getYear(),
                sequenceService.next(BusinessSequence.CONTRACT_NUMBER)));
        contract.setClient(client);
        contract.setVehicle(vehicle);
        contract.setCreatedBy(userRepository.getReferenceById(currentUserProvider.currentUserId()));
        contract.setStartDate(start);
        contract.setEndDate(end);
        contract.setDailyRate(vehicle.getDailyRate());
        contract.setTotalAmount(BillingCalculator.rentalTotal(vehicle.getDailyRate(), start, end));
        contract.setBillingFrequency(BillingCalculator.defaultFrequency(start, end));
        contract.setStatus(ContractStatus.PENDIENTE);
        contract.setNotes(blankToNull(notes));
        if (conditions != null) {
            applyConditions(contract, conditions);
        }
        return contract;
    }

    private static void applyConditions(Contract contract, ContractConditions conditions) {
        if (conditions.billingFrequency() != null) {
            contract.setBillingFrequency(conditions.billingFrequency());
        }
        if (conditions.depositAmount() != null) {
            contract.setDepositAmount(conditions.depositAmount());
        }
        contract.setMileageLimitKm(conditions.mileageLimitKm());
        contract.setExtraKmRate(conditions.extraKmRate());
    }

    private void cancelPending(Contract contract, String reason) {
        contract.setStatus(ContractStatus.CANCELADO);
        contract.setCancellationReason(reason);
        contract.setCancelledAt(Instant.now(clock));
        auditService.record(AuditAction.STATUS_CHANGE, CONTRACT_ENTITY, contract.getId(),
                values("status", ContractStatus.PENDIENTE), values("status", ContractStatus.CANCELADO, "reason", reason));
        alertService.resolveAutomatically(REQUEST_ALERTS, AlertTarget.contract(contract.getId()));
        rentalCatalogCache.invalidateAfterCommit();
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("REQUEST_CHANGED", Instant.now(clock)));
    }

    /** Devolución (HU-06-05) o terminación anticipada (HU-06-06): acta, cargos, vehículo y factura de cierre. */
    private void close(Contract contract, ReturnRequest request, ContractStatus finalStatus, String cancellationReason) {
        int deliveryKm = deliveryMileage(contract);
        if (request.mileageKm() < deliveryKm) {
            throw new BusinessRuleException(INVALID_MILEAGE,
                    "El kilometraje de devolución no puede ser menor al de entrega (" + deliveryKm + " km).");
        }
        LocalDate returnDate = returnDate(contract, request.actualReturnDate());
        UUID actorId = currentUserProvider.currentUserId();
        saveInspection(contract, InspectionType.DEVOLUCION, request.mileageKm(), request.fuelLevelPct(),
                request.exteriorCondition(), request.interiorCondition(), request.hasDamages(),
                request.damagesDescription(), actorId);

        ContractStatus previous = contract.getStatus();
        contract.setStatus(finalStatus);
        contract.setActualReturnDate(returnDate);
        if (finalStatus == ContractStatus.CANCELADO) {
            contract.setCancellationReason(cancellationReason);
            contract.setCancelledAt(Instant.now(clock));
        }

        Vehicle vehicle = vehicleRepository.findByIdForUpdate(contract.getVehicle().getId()).orElseThrow();
        if (request.mileageKm() > vehicle.getMileageKm()) {
            vehicle.setMileageKm(request.mileageKm());
        }
        vehicleStatusService.changeStatus(vehicle,
                request.toMaintenance() ? VehicleStatus.MANTENIMIENTO : VehicleStatus.DISPONIBLE,
                "Devolución del contrato " + contract.getContractNumber(), actorId);

        invoiceService.issueClosingInvoice(contract, closingCharges(contract, deliveryKm, request, returnDate));
        alertService.resolveAutomatically(CONTRACT_ALERTS, AlertTarget.contract(contract.getId()));
        auditService.record(AuditAction.STATUS_CHANGE, CONTRACT_ENTITY, contract.getId(), values("status", previous),
                values("status", finalStatus, "mileageKm", request.mileageKm(), "returnDate", returnDate.toString(),
                        "reason", cancellationReason));
        eventPublisher.publishEvent(new DashboardKpisChangedEvent("CONTRACT_CLOSED", Instant.now(clock)));
    }

    /** Cargos de cierre RN-06-08 (importes con IGV incluido). */
    private static List<Charge> closingCharges(Contract contract, int deliveryKm, ReturnRequest request,
            LocalDate returnDate) {
        List<Charge> charges = new ArrayList<>();
        long kmDriven = Math.max(0, request.mileageKm() - deliveryKm);
        if (contract.getMileageLimitKm() != null && contract.getExtraKmRate() != null) {
            long extraKm = Math.max(0, kmDriven - contract.getMileageLimitKm());
            if (extraKm > 0 && contract.getExtraKmRate().signum() > 0) {
                charges.add(new Charge(InvoiceItemType.KILOMETRAJE_EXTRA,
                        "Kilometraje extra: " + extraKm + " km sobre el límite de " + contract.getMileageLimitKm() + " km",
                        BigDecimal.valueOf(extraKm), contract.getExtraKmRate()));
            }
        }
        long late = lateDays(contract, returnDate);
        if (late > 0) {
            charges.add(new Charge(InvoiceItemType.PENALIDAD,
                    "Penalidad por " + late + (late == 1 ? " día" : " días") + " de retraso en la devolución",
                    BigDecimal.valueOf(late), contract.getDailyRate()));
        }
        if (request.fuelCharge() != null && request.fuelCharge().signum() > 0) {
            charges.add(new Charge(InvoiceItemType.COMBUSTIBLE, "Combustible faltante", BigDecimal.ONE, request.fuelCharge()));
        }
        if (request.damageCharge() != null && request.damageCharge().signum() > 0) {
            String detail = request.damagesDescription() != null ? ": " + request.damagesDescription() : "";
            charges.add(new Charge(InvoiceItemType.DANIO, truncate("Daños al vehículo" + detail, 255), BigDecimal.ONE,
                    request.damageCharge()));
        }
        return charges;
    }

    private static long lateDays(Contract contract, LocalDate returnDate) {
        return Math.max(0, ChronoUnit.DAYS.between(contract.getEndDate(), returnDate));
    }

    private LocalDate returnDate(Contract contract, LocalDate requested) {
        LocalDate today = LocalDate.now(clock);
        LocalDate date = requested != null ? requested : today;
        if (date.isAfter(today) || date.isBefore(contract.getStartDate())) {
            throw new BusinessRuleException(INVALID_RETURN_DATE,
                    "La fecha de devolución debe estar entre el inicio del contrato y hoy.");
        }
        return date;
    }

    private int deliveryMileage(Contract contract) {
        return inspectionRepository.findByContractIdAndInspectionType(contract.getId(), InspectionType.ENTREGA)
                .map(VehicleInspection::getMileageKm)
                .orElseThrow(() -> new BusinessRuleException(INVALID_STATUS_TRANSITION,
                        "El contrato no tiene acta de entrega."));
    }

    private void saveInspection(Contract contract, InspectionType type, Integer mileageKm, Short fuel, String exterior,
            String interior, boolean damagesFound, String damagesDescription, UUID actorId) {
        VehicleInspection inspection = new VehicleInspection();
        inspection.setContract(contract);
        inspection.setInspectionType(type);
        inspection.setMileageKm(mileageKm);
        inspection.setFuelLevelPct(fuel);
        inspection.setExteriorCondition(blankToNull(exterior));
        inspection.setInteriorCondition(blankToNull(interior));
        inspection.setDamagesFound(damagesFound);
        inspection.setDamagesDescription(damagesFound ? blankToNull(damagesDescription) : null);
        inspection.setInspectedBy(userRepository.getReferenceById(actorId));
        inspection.setInspectedAt(Instant.now(clock));
        inspectionRepository.save(inspection);
    }

    // ------------------------------------------------------------------ auxiliares

    private Contract findAccessible(UUID id) {
        Contract contract = contractRepository.findWithDetailsById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Contrato", id));
        clientScope.requireAccess(contract.getClient().getId(), "Contrato", id);
        return contract;
    }

    private Contract findForUpdate(UUID id) {
        return contractRepository.findWithDetailsById(id).orElseThrow(() -> ResourceNotFoundException.of("Contrato", id));
    }

    private ContractResponse reload(UUID id) {
        contractRepository.flush();
        return toResponse(contractRepository.findWithDetailsById(id).orElseThrow());
    }

    private ContractResponse toResponse(Contract contract) {
        List<InvoiceBalance> invoices = invoiceRepository.findBalancesByContractIds(List.of(contract.getId()));
        BigDecimal invoiced = invoices.stream().filter(i -> i.status() != InvoiceStatus.ANULADA)
                .map(InvoiceBalance::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal balance = sumBalances(invoices).getOrDefault(contract.getId(), BigDecimal.ZERO);
        return mapper.toResponse(contract, inspectionRepository.findByContractIdOrderByInspectedAtAsc(contract.getId()),
                invoiced, balance, LocalDate.now(clock));
    }

    private Map<UUID, BigDecimal> balancesByContract(List<UUID> contractIds) {
        return sumBalances(invoiceRepository.findBalancesByContractIds(contractIds));
    }

    private static Map<UUID, BigDecimal> sumBalances(List<InvoiceBalance> invoices) {
        return invoices.stream().filter(i -> i.status() != InvoiceStatus.ANULADA)
                .collect(Collectors.groupingBy(InvoiceBalance::contractId,
                        Collectors.reducing(BigDecimal.ZERO, i -> i.balanceDue().max(BigDecimal.ZERO), BigDecimal::add)));
    }

    private static Map<String, Object> snapshot(Contract contract) {
        return values("number", contract.getContractNumber(), "vehicle", contract.getVehicle().getPlate(),
                "startDate", contract.getStartDate().toString(), "endDate", contract.getEndDate().toString(),
                "dailyRate", contract.getDailyRate(), "totalAmount", contract.getTotalAmount(),
                "billingFrequency", contract.getBillingFrequency());
    }

    private static Specification<Contract> toSpecification(ContractFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            var client = root.join("client", JoinType.INNER);
            var vehicle = root.join("vehicle", JoinType.INNER);
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (Boolean.TRUE.equals(filter.pendingApproval())) {
                predicates.add(cb.equal(root.get("status"), ContractStatus.PENDIENTE));
                predicates.add(cb.isNull(root.get("approvedAt")));
            }
            if (filter.clientId() != null) {
                predicates.add(cb.equal(client.get("id"), filter.clientId()));
            }
            if (filter.vehicleId() != null) {
                predicates.add(cb.equal(vehicle.get("id"), filter.vehicleId()));
            }
            // Contratos cuyo periodo se cruza con [from, to].
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("endDate"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startDate"), filter.to()));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String like = "%" + filter.q().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("contractNumber")), like),
                        cb.like(cb.lower(client.get("fullName")), like),
                        cb.like(cb.lower(client.get("documentNumber")), like),
                        cb.like(cb.lower(vehicle.get("plate")), like)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
