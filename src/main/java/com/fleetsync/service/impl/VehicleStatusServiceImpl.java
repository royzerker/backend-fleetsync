package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleStatusHistory;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.event.VehicleStatusChangedEvent;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleStatusHistoryRepository;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.VehicleStatusService;
import com.fleetsync.service.cache.RentalCatalogCache;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VehicleStatusServiceImpl implements VehicleStatusService {

    private final VehicleStatusHistoryRepository historyRepository;
    private final UserAccountRepository userRepository;
    private final AuditService auditService;
    private final RentalCatalogCache rentalCatalogCache;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeStatus(Vehicle vehicle, VehicleStatus newStatus, String reason, UUID actorUserId) {
        VehicleStatus previous = vehicle.getStatus();
        if (previous == newStatus) {
            return;
        }
        vehicle.setStatus(newStatus);
        saveHistory(vehicle, previous, newStatus, reason, actorUserId);
        auditService.recordAs(actorUserId, AuditAction.STATUS_CHANGE, "vehicle", vehicle.getId(),
                values("status", previous), values("status", newStatus, "reason", reason));
        rentalCatalogCache.invalidateAfterCommit();
        eventPublisher.publishEvent(new VehicleStatusChangedEvent(vehicle.getId(), vehicle.getPlate(), previous,
                newStatus, reason, Instant.now(clock)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordInitialStatus(Vehicle vehicle, UUID actorUserId) {
        saveHistory(vehicle, null, vehicle.getStatus(), "Registro del vehículo", actorUserId);
    }

    private void saveHistory(Vehicle vehicle, VehicleStatus previous, VehicleStatus next, String reason,
            UUID actorUserId) {
        VehicleStatusHistory history = new VehicleStatusHistory();
        history.setVehicle(vehicle);
        history.setPreviousStatus(previous);
        history.setNewStatus(next);
        history.setReason(reason);
        if (actorUserId != null) {
            history.setChangedBy(userRepository.getReferenceById(actorUserId));
        }
        historyRepository.save(history);
    }
}
