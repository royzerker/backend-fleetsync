package com.fleetsync.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fleetsync.dto.request.TelemetryRequests.PositionFilter;
import com.fleetsync.dto.response.TrackingResponses.RouteResponse;
import com.fleetsync.dto.response.TrackingResponses.VehiclePositionResponse;

public interface TrackingService {
    String INVALID_ROUTE_RANGE = "INVALID_ROUTE_RANGE";

    List<VehiclePositionResponse> positions(PositionFilter filter);

    RouteResponse route(UUID vehicleId, Instant from, Instant to);
}
