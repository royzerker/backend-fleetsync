package com.fleetsync.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.TelemetryRequests.PositionFilter;
import com.fleetsync.dto.request.TelemetryRequests.TelemetryBatchRequest;
import com.fleetsync.dto.request.TelemetryRequests.TelemetryReading;
import com.fleetsync.dto.response.TrackingResponses.RouteResponse;
import com.fleetsync.dto.response.TrackingResponses.VehiclePositionResponse;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.service.TelemetryService;
import com.fleetsync.service.TrackingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Monitoreo GPS (PRD-04). La ingesta no usa JWT: la autentica
 * {@code DeviceApiKeyFilter} con {@code X-Device-Key} (SecurityConfig.DEVICE_ENDPOINTS).
 */
@Tag(name = "Monitoreo GPS")
@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TrackingController {

    private final TelemetryService telemetryService;
    private final TrackingService trackingService;

    @Operation(summary = "Recibir una lectura GPS", description = "Cabecera X-Device-Key. 202 sin cuerpo.")
    @PostMapping("/telemetry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void ingest(@Valid @RequestBody TelemetryReading reading) {
        telemetryService.ingestFromDevice(reading);
    }

    @Operation(summary = "Recibir un lote de lecturas", description = "Cabecera X-Device-Key. Hasta 100 lecturas.")
    @PostMapping("/telemetry/batch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void ingestBatch(@Valid @RequestBody TelemetryBatchRequest request) {
        telemetryService.ingestBatchFromDevice(request.readings());
    }

    @Operation(summary = "Snapshot de posiciones", description = "Permiso: tracking.read. Vehículos activos.")
    @PreAuthorize("hasAuthority('tracking.read')")
    @GetMapping("/positions")
    public List<VehiclePositionResponse> positions(
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) UUID categoryId) {
        return trackingService.positions(new PositionFilter(status, categoryId));
    }

    @Operation(summary = "Recorrido histórico", description = "Permiso: tracking.read. Máximo 7 días; hasta 2 000 puntos.")
    @PreAuthorize("hasAuthority('tracking.read')")
    @GetMapping("/vehicles/{vehicleId}/route")
    public RouteResponse route(@PathVariable UUID vehicleId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return trackingService.route(vehicleId, from, to);
    }
}
