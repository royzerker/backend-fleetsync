package com.fleetsync.controller;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceCancelRequest;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceCompleteRequest;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceFilter;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceSaveRequest;
import com.fleetsync.dto.request.MaintenanceRequests.MaintenanceStartRequest;
import com.fleetsync.dto.response.MaintenanceResponses.MaintenanceResponse;
import com.fleetsync.dto.response.MaintenanceResponses.VehicleMaintenanceHistory;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.MaintenanceType;
import com.fleetsync.service.MaintenanceService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Mantenimientos de la flota (PRD-05). */
@Tag(name = "Mantenimiento")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    @Operation(summary = "Listar mantenimientos", description = "Permiso: maintenance.read. `from`/`to` sobre la fecha programada.")
    @PreAuthorize("hasAuthority('maintenance.read')")
    @GetMapping("/maintenance-records")
    public PageResponse<MaintenanceResponse> list(
            @RequestParam(required = false) UUID vehicleId,
            @RequestParam(required = false) MaintenanceStatus status,
            @RequestParam(required = false) MaintenanceType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "scheduledDate", direction = Sort.Direction.ASC) Pageable pageable) {
        return maintenanceService.list(new MaintenanceFilter(vehicleId, status, type, from, to), pageable);
    }

    @Operation(summary = "Ver mantenimiento", description = "Permiso: maintenance.read.")
    @PreAuthorize("hasAuthority('maintenance.read')")
    @GetMapping("/maintenance-records/{id}")
    public MaintenanceResponse get(@PathVariable UUID id) {
        return maintenanceService.get(id);
    }

    @Operation(summary = "Programar mantenimiento", description = "Permiso: maintenance.create. Si la fecha cae en un contrato del "
            + "vehículo responde 409 MAINTENANCE_OVERLAPS_CONTRACT salvo `confirmOverlap = true`.")
    @PreAuthorize("hasAuthority('maintenance.create')")
    @PostMapping("/maintenance-records")
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceResponse schedule(@Valid @RequestBody MaintenanceSaveRequest request) {
        return maintenanceService.schedule(request);
    }

    @Operation(summary = "Editar mantenimiento programado", description = "Permiso: maintenance.update. Solo PROGRAMADO.")
    @PreAuthorize("hasAuthority('maintenance.update')")
    @PutMapping("/maintenance-records/{id}")
    public MaintenanceResponse update(@PathVariable UUID id, @Valid @RequestBody MaintenanceSaveRequest request) {
        return maintenanceService.update(id, request);
    }

    @Operation(summary = "Iniciar", description = "Permiso: maintenance.update. El vehículo pasa a MANTENIMIENTO.")
    @PreAuthorize("hasAuthority('maintenance.update')")
    @PostMapping("/maintenance-records/{id}/start")
    public MaintenanceResponse start(@PathVariable UUID id,
            @Valid @RequestBody(required = false) MaintenanceStartRequest request) {
        return maintenanceService.start(id, request != null ? request.mileageKm() : null);
    }

    @Operation(summary = "Completar", description = "Permiso: maintenance.update. Libera el vehículo si no hay otro en proceso.")
    @PreAuthorize("hasAuthority('maintenance.update')")
    @PostMapping("/maintenance-records/{id}/complete")
    public MaintenanceResponse complete(@PathVariable UUID id, @Valid @RequestBody MaintenanceCompleteRequest request) {
        return maintenanceService.complete(id, request);
    }

    @Operation(summary = "Cancelar", description = "Permiso: maintenance.update. Motivo obligatorio.")
    @PreAuthorize("hasAuthority('maintenance.update')")
    @PostMapping("/maintenance-records/{id}/cancel")
    public MaintenanceResponse cancel(@PathVariable UUID id, @Valid @RequestBody MaintenanceCancelRequest request) {
        return maintenanceService.cancel(id, request.reason());
    }

    @Operation(summary = "Historial de mantenimientos del vehículo", description = "Permiso: maintenance.read. Con costo acumulado.")
    @PreAuthorize("hasAuthority('maintenance.read')")
    @GetMapping("/vehicles/{id}/maintenance-records")
    public VehicleMaintenanceHistory vehicleHistory(@PathVariable UUID id) {
        return maintenanceService.vehicleHistory(id);
    }
}
