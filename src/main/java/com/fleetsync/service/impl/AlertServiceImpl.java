package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.AlertRequests.AlertFilter;
import com.fleetsync.dto.response.AlertResponses.AlertResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.Alert;
import com.fleetsync.entity.AlertNotification;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.event.NotificationsCreatedEvent;
import com.fleetsync.event.NotificationsCreatedEvent.Delivery;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.AlertMapper;
import com.fleetsync.repository.AlertNotificationRepository;
import com.fleetsync.repository.AlertRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.repository.SlaComplianceRecordRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.service.AlertRouting;
import com.fleetsync.service.AlertRouting.Route;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AuditService;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertServiceImpl implements AlertService {

    public static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";

    /** Estados en los que una alerta sigue "viva" (idempotencia y autorresolución). */
    private static final Set<AlertStatus> OPEN = EnumSet.of(AlertStatus.ABIERTA, AlertStatus.LEIDA);
    private static final String ALERT_ENTITY = "alert";

    private final AlertRepository alertRepository;
    private final AlertNotificationRepository notificationRepository;
    private final UserAccountRepository userRepository;
    private final VehicleRepository vehicleRepository;
    private final ContractRepository contractRepository;
    private final InvoiceRepository invoiceRepository;
    private final MaintenanceRecordRepository maintenanceRepository;
    private final SlaComplianceRecordRepository slaComplianceRepository;
    private final CurrentUserProvider currentUserProvider;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final AlertMapper mapper;
    private final Clock clock;

    // ------------------------------------------------------------------ generación

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> raise(AlertRequest request) {
        requireSingleTarget(request.target());
        boolean duplicate = alertRepository.exists(Specification.<Alert>where(
                (root, query, cb) -> cb.and(
                        cb.equal(root.get("alertType"), request.type()),
                        cb.equal(root.get("triggerDate"), request.triggerDate()),
                        root.get("status").in(OPEN)))
                .and(sameTarget(request.target())));
        if (duplicate) {
            return Optional.empty();
        }

        Route route = AlertRouting.of(request.type());
        Alert alert = new Alert();
        alert.setAlertType(request.type());
        alert.setSeverity(request.severity() != null ? request.severity() : route.defaultSeverity());
        alert.setTitle(request.title());
        alert.setMessage(request.message());
        alert.setTriggerDate(request.triggerDate());
        applyTarget(alert, request.target());
        alertRepository.save(alert);

        List<AlertNotification> notifications = recipients(route, request.target()).stream().map(recipient -> {
            AlertNotification notification = new AlertNotification();
            notification.setAlert(alert);
            notification.setRecipient(recipient);
            return notification;
        }).toList();
        notificationRepository.saveAll(notifications);
        notificationRepository.flush();

        eventPublisher.publishEvent(new NotificationsCreatedEvent(notifications.stream()
                .map(n -> new Delivery(n.getId(), n.getRecipient().getId(), mapper.toMessage(n)))
                .toList()));
        log.info("Alerta {} creada ({} destinatarios): {}", request.type(), notifications.size(), request.title());
        return Optional.of(alert.getId());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int resolveAutomatically(Set<AlertType> types, AlertTarget target) {
        requireSingleTarget(target);
        List<Alert> alerts = alertRepository.findAll(Specification.<Alert>where(
                (root, query, cb) -> cb.and(root.get("alertType").in(types), root.get("status").in(OPEN)))
                .and(sameTarget(target)));
        Instant now = Instant.now(clock);
        alerts.forEach(alert -> {
            alert.setStatus(AlertStatus.RESUELTA);
            alert.setResolvedBy(null);
            alert.setResolvedAt(now);
        });
        return alerts.size();
    }

    // ------------------------------------------------------------------ bandeja

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AlertResponse> search(AlertFilter filter, Pageable pageable) {
        return PageResponse.from(alertRepository.findAll(toSpecification(filter), pageable), mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public AlertResponse get(UUID id) {
        return mapper.toResponse(findAlert(id));
    }

    @Override
    @Transactional
    public AlertResponse markRead(UUID id) {
        Alert alert = findAlert(id);
        requireStatus(alert, EnumSet.of(AlertStatus.ABIERTA), "Solo una alerta abierta puede marcarse como leída.");
        alert.setStatus(AlertStatus.LEIDA);
        return mapper.toResponse(alert);
    }

    @Override
    @Transactional
    public AlertResponse resolve(UUID id) {
        Alert alert = findAlert(id);
        requireStatus(alert, OPEN, "La alerta ya está cerrada.");
        AlertStatus previous = alert.getStatus();
        alert.setStatus(AlertStatus.RESUELTA);
        alert.setResolvedBy(userRepository.getReferenceById(currentUserProvider.currentUserId()));
        alert.setResolvedAt(Instant.now(clock));
        auditService.record(AuditAction.STATUS_CHANGE, ALERT_ENTITY, id, values("status", previous),
                values("status", AlertStatus.RESUELTA));
        return mapper.toResponse(alertRepository.saveAndFlush(alert));
    }

    @Override
    @Transactional
    public AlertResponse dismiss(UUID id, String reason) {
        Alert alert = findAlert(id);
        requireStatus(alert, OPEN, "La alerta ya está cerrada.");
        AlertStatus previous = alert.getStatus();
        alert.setStatus(AlertStatus.DESCARTADA);
        alert.setResolvedBy(userRepository.getReferenceById(currentUserProvider.currentUserId()));
        alert.setResolvedAt(Instant.now(clock));
        auditService.record(AuditAction.STATUS_CHANGE, ALERT_ENTITY, id, values("status", previous),
                values("status", AlertStatus.DESCARTADA, "reason", reason));
        return mapper.toResponse(alertRepository.saveAndFlush(alert));
    }

    // ------------------------------------------------------------------ auxiliares

    private Alert findAlert(UUID id) {
        return alertRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Alerta", id));
    }

    private static void requireStatus(Alert alert, Set<AlertStatus> allowed, String message) {
        if (!allowed.contains(alert.getStatus())) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION, message);
        }
    }

    private static void requireSingleTarget(AlertTarget target) {
        long references = target == null ? 0 : Stream.of(target.vehicleId(), target.contractId(),
                target.invoiceId(), target.maintenanceRecordId(), target.slaComplianceRecordId())
                .filter(Objects::nonNull).count();
        if (references > 1) {
            throw new IllegalArgumentException("Una alerta referencia como máximo una entidad (RN-09-05)");
        }
    }

    /** Personal activo de los roles de la ruta + el cliente dueño con cuenta activa (RN-09-02). */
    private List<UserAccount> recipients(Route route, AlertTarget target) {
        Map<UUID, UserAccount> recipients = new LinkedHashMap<>();
        if (!route.roles().isEmpty()) {
            userRepository.findByRoleCodeInAndActiveTrue(route.roles()).forEach(u -> recipients.put(u.getId(), u));
        }
        if (route.notifyOwner()) {
            owner(target).filter(UserAccount::isActive).ifPresent(u -> recipients.putIfAbsent(u.getId(), u));
        }
        return new ArrayList<>(recipients.values());
    }

    /** Cuenta del cliente dueño del contrato o de la factura referenciada. */
    private Optional<UserAccount> owner(AlertTarget target) {
        if (target == null) {
            return Optional.empty();
        }
        Optional<Client> client = Optional.empty();
        if (target.contractId() != null) {
            client = contractRepository.findById(target.contractId()).map(c -> c.getClient());
        } else if (target.invoiceId() != null) {
            client = invoiceRepository.findById(target.invoiceId()).map(i -> i.getContract().getClient());
        }
        return client.map(Client::getUserAccount);
    }

    private void applyTarget(Alert alert, AlertTarget target) {
        if (target == null) {
            return;
        }
        if (target.vehicleId() != null) {
            alert.setVehicle(vehicleRepository.getReferenceById(target.vehicleId()));
        }
        if (target.contractId() != null) {
            alert.setContract(contractRepository.getReferenceById(target.contractId()));
        }
        if (target.invoiceId() != null) {
            alert.setInvoice(invoiceRepository.getReferenceById(target.invoiceId()));
        }
        if (target.maintenanceRecordId() != null) {
            alert.setMaintenanceRecord(maintenanceRepository.getReferenceById(target.maintenanceRecordId()));
        }
        if (target.slaComplianceRecordId() != null) {
            alert.setSlaComplianceRecord(slaComplianceRepository.getReferenceById(target.slaComplianceRecordId()));
        }
    }

    /** Misma entidad referenciada; las FK no indicadas deben ser null. */
    private static Specification<Alert> sameTarget(AlertTarget target) {
        AlertTarget t = target != null ? target : new AlertTarget(null, null, null, null, null);
        return (root, query, cb) -> cb.and(
                refEquals(root, cb, "vehicle", t.vehicleId()),
                refEquals(root, cb, "contract", t.contractId()),
                refEquals(root, cb, "invoice", t.invoiceId()),
                refEquals(root, cb, "maintenanceRecord", t.maintenanceRecordId()),
                refEquals(root, cb, "slaComplianceRecord", t.slaComplianceRecordId()));
    }

    private static Predicate refEquals(Root<Alert> root, CriteriaBuilder cb, String attribute, UUID id) {
        return id == null ? cb.isNull(root.get(attribute)) : cb.equal(root.get(attribute).get("id"), id);
    }

    private static Specification<Alert> toSpecification(AlertFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.type() != null) {
                predicates.add(cb.equal(root.get("alertType"), filter.type()));
            }
            if (filter.severity() != null) {
                predicates.add(cb.equal(root.get("severity"), filter.severity()));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("triggerDate"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("triggerDate"), filter.to()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
