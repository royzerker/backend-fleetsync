package com.fleetsync.service;

import java.util.UUID;

import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.VehicleStatus;

/**
 * Único punto para cambiar el estado operativo de un vehículo (PRD-03 RN-03-06):
 * escribe {@code vehicle_status_history}, audita, invalida el catálogo de alquiler
 * y publica {@code VehicleStatusChangedEvent}. Lo usan flota (cambio manual),
 * mantenimiento (PRD-05) y contratos (PRD-06). No valida reglas de negocio: eso
 * es responsabilidad de cada llamador.
 */
public interface VehicleStatusService {

    /**
     * @param actorUserId usuario que provoca el cambio, o {@code null} si es automático del sistema
     */
    void changeStatus(Vehicle vehicle, VehicleStatus newStatus, String reason, UUID actorUserId);

    /** Fila inicial del historial al registrar un vehículo ({@code previous_status = null}). */
    void recordInitialStatus(Vehicle vehicle, UUID actorUserId);
}
