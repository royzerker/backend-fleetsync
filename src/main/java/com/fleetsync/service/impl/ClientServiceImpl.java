package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.ClientRequests.ClientFilter;
import com.fleetsync.dto.request.ClientRequests.ClientProfileUpdateRequest;
import com.fleetsync.dto.request.ClientRequests.ClientSaveRequest;
import com.fleetsync.dto.request.ClientRequests.ClientStatusRequest;
import com.fleetsync.dto.response.ClientResponses.ClientContractSummary;
import com.fleetsync.dto.response.ClientResponses.ClientDelinquency;
import com.fleetsync.dto.response.ClientResponses.ClientInvoiceSummary;
import com.fleetsync.dto.response.ClientResponses.ClientProfileResponse;
import com.fleetsync.dto.response.ClientResponses.ClientResponse;
import com.fleetsync.dto.response.ClientResponses.ClientSummaryResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.ClientStatus;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.DocumentType;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.ClientMapper;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.ClientDelinquencyService;
import com.fleetsync.service.ClientService;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ClientServiceImpl implements ClientService {

    public static final String DOCUMENT_CHANGE_NOT_ALLOWED = "DOCUMENT_CHANGE_NOT_ALLOWED";
    public static final String CLIENT_HAS_OPEN_CONTRACTS = "CLIENT_HAS_OPEN_CONTRACTS";
    public static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";

    private static final Set<ContractStatus> OPEN_CONTRACTS =
            EnumSet.of(ContractStatus.PENDIENTE, ContractStatus.ACTIVO, ContractStatus.VENCIDO);
    private static final Set<String> SORTABLE = Set.of("fullName", "createdAt", "overdueAmount");
    private static final String OVERDUE_SORT = "overdueAmount";
    private static final int NOTES_MAX = 500;
    private static final String CLIENT_ENTITY = "client";

    private final ClientRepository clientRepository;
    private final ContractRepository contractRepository;
    private final ClientDelinquencyService delinquencyService;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;
    private final ClientMapper mapper;
    private final Clock clock;

    // ------------------------------------------------------------------ consulta

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ClientSummaryResponse> list(ClientFilter filter, Pageable pageable) {
        Specification<Client> spec = withPaymentStatus(toSpecification(filter), filter);
        Sort.Order overdueOrder = pageable.getSort().getOrderFor(OVERDUE_SORT);
        Sort sort = Sort.by(pageable.getSort().stream()
                .filter(order -> SORTABLE.contains(order.getProperty()) && !OVERDUE_SORT.equals(order.getProperty()))
                .toList());
        if (overdueOrder != null) {
            spec = spec.and(delinquencyService.orderByOverdueAmount(overdueOrder.isAscending()));
        } else if (sort.isUnsorted()) {
            sort = Sort.by("fullName");
        }
        Page<Client> page = clientRepository.findAll(spec,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort));
        Map<UUID, ClientDelinquency> debts = delinquencyService.forClients(
                page.getContent().stream().map(Client::getId).toList());
        return PageResponse.from(page, client -> mapper.toSummary(client, debts.get(client.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public ClientResponse get(UUID id) {
        return toResponse(findClient(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClientContractSummary> contracts(UUID id) {
        findClient(id);
        return contractRepository.findByClientIdOrderByStartDateDesc(id).stream().map(mapper::toSummary).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClientInvoiceSummary> invoices(UUID id) {
        findClient(id);
        return delinquencyService.invoicesOf(id).stream().map(mapper::toSummary).toList();
    }

    // ------------------------------------------------------------------ alta y edición

    @Override
    @Transactional
    public ClientResponse create(ClientSaveRequest request) {
        requireUniqueDocument(request.documentType(), request.documentNumber(), null);
        requireUniqueEmail(request.email(), null);
        Client client = new Client();
        client.setDocumentType(request.documentType());
        client.setDocumentNumber(request.documentNumber());
        applyEditable(client, request);
        clientRepository.save(client);
        auditService.record(AuditAction.CREATE, CLIENT_ENTITY, client.getId(), null, snapshot(client));
        return toResponse(client);
    }

    @Override
    @Transactional
    public ClientResponse update(UUID id, ClientSaveRequest request) {
        Client client = findClient(id);
        boolean documentChanges = client.getDocumentType() != request.documentType()
                || !client.getDocumentNumber().equals(request.documentNumber());
        if (documentChanges) {
            if (currentUserProvider.get().role() != RoleCode.ADMINISTRADOR) {
                throw new BusinessRuleException(DOCUMENT_CHANGE_NOT_ALLOWED,
                        "Solo un administrador puede cambiar el documento del cliente.");
            }
            requireUniqueDocument(request.documentType(), request.documentNumber(), id);
        }
        if (!client.getEmail().equalsIgnoreCase(request.email())) {
            requireUniqueEmail(request.email(), id);
        }
        Map<String, Object> before = snapshot(client);
        client.setDocumentType(request.documentType());
        client.setDocumentNumber(request.documentNumber());
        applyEditable(client, request);
        clientRepository.saveAndFlush(client);
        auditService.record(AuditAction.UPDATE, CLIENT_ENTITY, id, before, snapshot(client));
        return toResponse(client);
    }

    @Override
    @Transactional
    public ClientResponse changeStatus(UUID id, ClientStatusRequest request) {
        Client client = findClient(id);
        ClientStatus previous = client.getStatus();
        if (previous == request.status()) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION,
                    "El cliente ya está en estado " + previous.name().toLowerCase(Locale.ROOT) + ".");
        }
        if (request.status() == ClientStatus.INACTIVO
                && contractRepository.existsByClientIdAndStatusIn(id, OPEN_CONTRACTS)) {
            throw new BusinessRuleException(CLIENT_HAS_OPEN_CONTRACTS,
                    "No se puede inactivar un cliente con contratos pendientes, activos o vencidos.");
        }
        client.setStatus(request.status());
        client.setNotes(appendNote(client.getNotes(),
                "[" + LocalDate.now(clock) + "] " + request.status() + ": " + request.reason()));
        clientRepository.save(client);
        auditService.record(AuditAction.STATUS_CHANGE, CLIENT_ENTITY, id, values("status", previous),
                values("status", request.status(), "reason", request.reason()));
        return toResponse(client);
    }

    // ------------------------------------------------------------------ mi perfil

    @Override
    @Transactional(readOnly = true)
    public ClientProfileResponse myProfile() {
        return mapper.toProfile(currentClient());
    }

    @Override
    @Transactional
    public ClientProfileResponse updateMyProfile(ClientProfileUpdateRequest request) {
        Client client = currentClient();
        Map<String, Object> before = profileSnapshot(client);
        client.setPhone(request.phone());
        client.setAddress(request.address());
        client.setDriverLicenseNumber(request.driverLicenseNumber());
        client.setDriverLicenseExpiry(request.driverLicenseExpiry());
        clientRepository.save(client);
        auditService.record(AuditAction.UPDATE, CLIENT_ENTITY, client.getId(), before, profileSnapshot(client));
        return mapper.toProfile(client);
    }

    // ------------------------------------------------------------------ auxiliares

    private Client findClient(UUID id) {
        return clientRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Cliente", id));
    }

    /** Si el usuario no tiene ficha de cliente se responde 404 (CLAUDE.md §6.5). */
    private Client currentClient() {
        return clientRepository.findByUserAccountId(currentUserProvider.currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("No tienes una ficha de cliente asociada."));
    }

    private ClientResponse toResponse(Client client) {
        return mapper.toResponse(client, delinquencyService.forClient(client.getId()));
    }

    private void applyEditable(Client client, ClientSaveRequest request) {
        client.setClientType(request.documentType() == DocumentType.RUC ? ClientType.EMPRESA : ClientType.PERSONA);
        client.setFullName(request.fullName());
        client.setEmail(request.email());
        client.setPhone(request.phone());
        client.setAddress(request.address());
        client.setDriverLicenseNumber(request.driverLicenseNumber());
        client.setDriverLicenseExpiry(request.driverLicenseExpiry());
        client.setNotes(request.notes());
    }

    private void requireUniqueDocument(DocumentType type, String number, UUID currentId) {
        clientRepository.findByDocumentTypeAndDocumentNumber(type, number)
                .filter(existing -> !existing.getId().equals(currentId))
                .ifPresent(existing -> {
                    throw new ConflictException(AuthServiceImpl.DOCUMENT_ALREADY_EXISTS,
                            "Ya existe un cliente con " + type + " " + number + ".");
                });
    }

    private void requireUniqueEmail(String email, UUID currentId) {
        clientRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(currentId))
                .ifPresent(existing -> {
                    throw new ConflictException(AuthServiceImpl.EMAIL_ALREADY_EXISTS,
                            "Ya existe un cliente con ese correo electrónico.");
                });
    }

    /** Agrega el motivo al final de las notas; si no cabe, descarta lo más antiguo. */
    static String appendNote(String notes, String entry) {
        String combined = notes == null || notes.isBlank() ? entry : notes + "\n" + entry;
        return combined.length() <= NOTES_MAX ? combined : combined.substring(combined.length() - NOTES_MAX);
    }

    private static Map<String, Object> snapshot(Client client) {
        return values("documentType", client.getDocumentType(), "documentNumber", client.getDocumentNumber(),
                "fullName", client.getFullName(), "email", client.getEmail(), "phone", client.getPhone(),
                "address", client.getAddress(), "driverLicenseNumber", client.getDriverLicenseNumber(),
                "driverLicenseExpiry", Objects.toString(client.getDriverLicenseExpiry(), null));
    }

    private static Map<String, Object> profileSnapshot(Client client) {
        return values("phone", client.getPhone(), "address", client.getAddress(),
                "driverLicenseNumber", client.getDriverLicenseNumber(),
                "driverLicenseExpiry", Objects.toString(client.getDriverLicenseExpiry(), null));
    }

    private static Specification<Client> toSpecification(ClientFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            } else {
                predicates.add(cb.notEqual(root.get("status"), ClientStatus.INACTIVO));
            }
            if (filter.clientType() != null) {
                predicates.add(cb.equal(root.get("clientType"), filter.clientType()));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String like = "%" + filter.q().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), like),
                        cb.like(cb.lower(root.get("documentNumber")), like)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<Client> withPaymentStatus(Specification<Client> spec, ClientFilter filter) {
        return filter.paymentStatus() == null ? spec : spec.and(delinquencyService.hasPaymentStatus(filter.paymentStatus()));
    }
}
