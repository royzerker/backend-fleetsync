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

    MaintenanceResponse schedule(MaintenanceSaveRequest request);

    MaintenanceResponse update(UUID id, MaintenanceSaveRequest request);

    MaintenanceResponse start(UUID id, Integer mileageKm);

    MaintenanceResponse complete(UUID id, MaintenanceCompleteRequest request);

    MaintenanceResponse cancel(UUID id, String reason);

    boolean remind(UUID id, LocalDate today);
}
