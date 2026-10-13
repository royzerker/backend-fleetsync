package com.fleetsync.service.impl;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.TelemetryRequests.PositionFilter;
import com.fleetsync.dto.response.TrackingResponses.RoutePoint;
import com.fleetsync.dto.response.TrackingResponses.RouteResponse;
import com.fleetsync.dto.response.TrackingResponses.VehiclePositionResponse;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.VehicleTelemetryRepository;
import com.fleetsync.service.TrackingService;
import com.fleetsync.service.cache.PositionCacheService;
import com.fleetsync.service.cache.PositionCacheService.CachedPosition;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TrackingServiceImpl implements TrackingService {

    private static final Duration MAX_ROUTE_RANGE = Duration.ofDays(7);
    private static final int MAX_ROUTE_POINTS = 2_000;
    private static final Set<ContractStatus> IN_USE = EnumSet.of(ContractStatus.ACTIVO, ContractStatus.VENCIDO);

    private final VehicleRepository vehicleRepository;
    private final ContractRepository contractRepository;
    private final VehicleTelemetryRepository telemetryRepository;
    private final PositionCacheService positionCache;

    @Override
    @Transactional(readOnly = true)
    public List<VehiclePositionResponse> positions(PositionFilter filter) {
        List<Vehicle> vehicles = vehicleRepository.findAll(toSpecification(filter), Sort.by("plate"));
        List<UUID> ids = vehicles.stream().map(Vehicle::getId).toList();
        Map<UUID, CachedPosition> cached = positionCache.findAll(ids);
        Map<UUID, Contract> contracts = ids.isEmpty() ? Map.of()
                : contractRepository.findByVehicleIdInAndStatusIn(ids, IN_USE).stream()
                        .collect(Collectors.toMap(c -> c.getVehicle().getId(), Function.identity(), (a, b) -> a));
        return vehicles.stream().map(v -> toResponse(v, cached.get(v.getId()), contracts.get(v.getId()))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RouteResponse route(UUID vehicleId, Instant from, Instant to) {
        if (!from.isBefore(to) || Duration.between(from, to).compareTo(MAX_ROUTE_RANGE) > 0) {
            throw new BusinessRuleException(INVALID_ROUTE_RANGE,
                    "El rango debe ser válido y de como máximo 7 días.");
        }
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> ResourceNotFoundException.of("Vehículo", vehicleId));
        long total = telemetryRepository.countByVehicleIdAndRecordedAtBetween(vehicleId, from, to);
        long step = Math.max(1, (total + MAX_ROUTE_POINTS - 1) / MAX_ROUTE_POINTS);
        List<RoutePoint> points = telemetryRepository.findRouteSampled(vehicleId, from, to, step).stream()
                .map(p -> new RoutePoint(p.getLatitude(), p.getLongitude(), p.getSpeedKmh(), p.getHeadingDeg(),
                        p.getRecordedAt()))
                .toList();
        return new RouteResponse(vehicleId, vehicle.getPlate(), from, to, total, step > 1, points);
    }

    private static VehiclePositionResponse toResponse(Vehicle vehicle, CachedPosition cached, Contract contract) {
        boolean useCache = cached != null
                && (vehicle.getLastLocationAt() == null || !cached.recordedAt().isBefore(vehicle.getLastLocationAt()));
        return new VehiclePositionResponse(
                vehicle.getId(),
                vehicle.getPlate(),
                vehicle.getModel().getBrand().getName(),
                vehicle.getModel().getName(),
                vehicle.getCategory().getId(),
                vehicle.getCategory().getName(),
                vehicle.getStatus(),
                useCache ? cached.latitude() : vehicle.getCurrentLatitude(),
                useCache ? cached.longitude() : vehicle.getCurrentLongitude(),
                useCache ? cached.speedKmh() : null,
                useCache ? cached.headingDeg() : null,
                useCache ? cached.recordedAt() : vehicle.getLastLocationAt(),
                contract != null ? contract.getId() : null,
                contract != null ? contract.getContractNumber() : null,
                contract != null ? contract.getClient().getFullName() : null);
    }

    private static Specification<Vehicle> toSpecification(PositionFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("active")));
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.categoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
