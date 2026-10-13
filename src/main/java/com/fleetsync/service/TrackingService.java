package com.fleetsync.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fleetsync.dto.request.TelemetryRequests.PositionFilter;
import com.fleetsync.dto.response.TrackingResponses.RouteResponse;
import com.fleetsync.dto.response.TrackingResponses.VehiclePositionResponse;

/** Consultas del monitoreo (PRD-04 HU-04-03 y HU-04-04). */
public interface TrackingService {

    String INVALID_ROUTE_RANGE = "INVALID_ROUTE_RANGE";

    /** Snapshot de los vehículos activos: Redis si tiene una posición más reciente, si no {@code vehicle}. */
    List<VehiclePositionResponse> positions(PositionFilter filter);

    /** Recorrido de como máximo 7 días, muestreado a 2 000 puntos. */
    RouteResponse route(UUID vehicleId, Instant from, Instant to);
}
