package com.fleetsync.service;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceCompleteRequest;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceFilter;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceSaveRequest;
import com.fleetsync.dto.response.MaintenanceResponses.MaintenanceResponse;
import com.fleetsync.dto.response.MaintenanceResponses.VehicleMaintenanceHistory;
import com.fleetsync.dto.response.PageResponse;

/** Mantenimientos y su sincronización con el estado del vehículo (PRD-05). */
public interface MaintenanceService {

    String VEHICLE_RENTED = "VEHICLE_RENTED";
    String VEHICLE_HAS_PENDING_CONTRACT = "VEHICLE_HAS_PENDING_CONTRACT";
    String MAINTENANCE_OVERLAPS_CONTRACT = "MAINTENANCE_OVERLAPS_CONTRACT";
    String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";
    String INVALID_SCHEDULED_DATE = "INVALID_SCHEDULED_DATE";
    String OUT_OF_SERVICE_REASON_REQUIRED = "OUT_OF_SERVICE_REASON_REQUIRED";

    PageResponse<MaintenanceResponse> list(MaintenanceFilter filter, Pageable pageable);

    MaintenanceResponse get(UUID id);

    VehicleMaintenanceHistory vehicleHistory(UUID vehicleId);

    /** HU-05-01: si la fecha cae en un contrato del vehículo y no se confirmó → 409 {@code MAINTENANCE_OVERLAPS_CONTRACT}. */
    MaintenanceResponse schedule(MaintenanceSaveRequest request);

    /** Solo PROGRAMADO (RN-05-03). */
    MaintenanceResponse update(UUID id, MaintenanceSaveRequest request);

    MaintenanceResponse start(UUID id, Integer mileageKm);

    MaintenanceResponse complete(UUID id, MaintenanceCompleteRequest request);

    MaintenanceResponse cancel(UUID id, String reason);

    /** Alerta MANTENIMIENTO_PROGRAMADO (job, transacción propia). */
    boolean remind(UUID id, LocalDate today);
}
