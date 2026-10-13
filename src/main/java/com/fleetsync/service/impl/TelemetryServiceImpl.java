package com.fleetsync.service.impl;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.dto.request.TelemetryRequests.TelemetryReading;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleTelemetry;
import com.fleetsync.event.VehiclePositionUpdatedEvent;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.RateLimitExceededException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.VehicleTelemetryRepository;
import com.fleetsync.security.RateLimitService;
import com.fleetsync.security.RateLimitService.Decision;
import com.fleetsync.security.RateLimitService.LimitType;
import com.fleetsync.service.TelemetryService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TelemetryServiceImpl implements TelemetryService {

    /** RN-04-02: tolerancia de reloj del dispositivo y antigüedad máxima aceptada. */
    private static final Duration MAX_FUTURE = Duration.ofMinutes(2);
    private static final Duration MAX_AGE = Duration.ofHours(24);

    private final VehicleRepository vehicleRepository;
    private final VehicleTelemetryRepository telemetryRepository;
    private final RateLimitService rateLimitService;
    private final ApplicationEventPublisher eventPublisher;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Override
    @Transactional
    public boolean ingest(TelemetryReading input) {
        // PostgreSQL guarda microsegundos: se normaliza para que BD, Redis y el evento usen la misma hora.
        TelemetryReading reading = withRecordedAt(input, input.recordedAt().truncatedTo(ChronoUnit.MICROS));
        Instant now = Instant.now(clock);
        if (reading.recordedAt().isAfter(now.plus(MAX_FUTURE)) || reading.recordedAt().isBefore(now.minus(MAX_AGE))) {
            throw new BusinessRuleException(INVALID_RECORDED_AT,
                    "La hora de la lectura debe estar entre las últimas 24 horas y 2 minutos en el futuro.");
        }
        Vehicle vehicle = vehicleRepository.findByGpsDeviceIdAndActiveTrue(reading.gpsDeviceId())
                .orElseThrow(() -> new ResourceNotFoundException(DEVICE_NOT_REGISTERED,
                        "El dispositivo GPS no está registrado en un vehículo activo."));

        VehicleTelemetry telemetry = new VehicleTelemetry();
        telemetry.setVehicle(vehicle);
        telemetry.setLatitude(reading.latitude());
        telemetry.setLongitude(reading.longitude());
        telemetry.setSpeedKmh(reading.speedKmh());
        telemetry.setHeadingDeg(reading.headingDeg());
        telemetry.setOdometerKm(reading.odometerKm());
        telemetry.setFuelLevelPct(reading.fuelLevelPct());
        telemetry.setEngineOn(reading.engineOn());
        telemetry.setRecordedAt(reading.recordedAt());
        telemetryRepository.save(telemetry);

        // Las lecturas atrasadas quedan en el histórico pero no mueven el marcador (HU-04-02).
        boolean moved = vehicleRepository.updateLastPosition(vehicle.getId(), reading.latitude(), reading.longitude(),
                reading.recordedAt(), reading.odometerKm()) == 1;
        if (moved) {
            eventPublisher.publishEvent(new VehiclePositionUpdatedEvent(vehicle.getId(), vehicle.getPlate(),
                    reading.latitude(), reading.longitude(), reading.speedKmh(), reading.headingDeg(),
                    vehicle.getStatus(), reading.recordedAt(), now));
        }
        return moved;
    }

    @Override
    @Transactional
    public void ingestFromDevice(TelemetryReading reading) {
        requireWithinRateLimit(reading.gpsDeviceId());
        ingest(reading);
    }

    @Override
    @Transactional
    public void ingestBatchFromDevice(List<TelemetryReading> readings) {
        readings.stream().map(TelemetryReading::gpsDeviceId).distinct().forEach(this::requireWithinRateLimit);
        readings.stream().sorted(Comparator.comparing(TelemetryReading::recordedAt)).forEach(this::ingest);
    }

    private static TelemetryReading withRecordedAt(TelemetryReading r, Instant recordedAt) {
        return new TelemetryReading(r.gpsDeviceId(), r.latitude(), r.longitude(), r.speedKmh(), r.headingDeg(),
                r.odometerKm(), r.fuelLevelPct(), r.engineOn(), recordedAt);
    }

    /** TRACKING_RATE_LIMIT_PER_MINUTE por dispositivo (CLAUDE.md §6.7); un lote cuenta como una petición. */
    private void requireWithinRateLimit(String gpsDeviceId) {
        Decision decision = rateLimitService.consume(LimitType.TRACKING, "device:" + gpsDeviceId,
                properties.rateLimit().trackingPerMinute());
        if (!decision.allowed()) {
            throw new RateLimitExceededException(decision.retryAfterSeconds());
        }
    }
}
