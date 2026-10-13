package com.fleetsync.event;

import java.time.Instant;
import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

/**
 * Evento de dominio: cambió el estado operativo de un vehículo (PRD-03 RN-03-06,
 * PRD-04 RN-04-05). Se publica dentro de la transacción; los listeners que avisan
 * al exterior (WebSocket, etapa 6) deben usar {@code @TransactionalEventListener(AFTER_COMMIT)}.
 */
public record VehicleStatusChangedEvent(
        UUID vehicleId,
        String plate,
        VehicleStatus previousStatus,
        VehicleStatus newStatus,
        String reason,
        Instant occurredAt) {
}
