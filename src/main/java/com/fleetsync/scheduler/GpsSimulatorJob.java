package com.fleetsync.scheduler;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.dto.request.TelemetryRequests.TelemetryReading;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.service.TelemetryService;

import lombok.extern.slf4j.Slf4j;

/**
 * Simulador GPS de desarrollo (PRD-04 HU-04-05): cada intervalo genera una
 * lectura por vehículo ALQUILADO y la procesa con el mismo
 * {@link TelemetryService#ingest} que el endpoint. Los vehículos sin dispositivo
 * reciben uno simulado {@code SIM-<placa>}. Los DISPONIBLE no se mueven.
 */
@Slf4j
@Component
@Profile("dev")
@ConditionalOnProperty(name = "fleetsync.tracking.simulator-enabled", havingValue = "true")
public class GpsSimulatorJob implements ManualJob {

    static final String JOB_NAME = "gps-simulator";

    /** Lima Metropolitana. */
    private static final double MIN_LAT = -12.25;
    private static final double MAX_LAT = -11.85;
    private static final double MIN_LNG = -77.15;
    private static final double MAX_LNG = -76.85;
    private static final double KM_PER_DEGREE = 111.32;
    private static final double MAX_SPEED_KMH = 80;

    private final VehicleRepository vehicleRepository;
    private final TelemetryService telemetryService;
    private final JobLockService jobLockService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final Duration interval;

    /** Estado de movimiento por vehículo (solo en memoria). */
    private final Map<UUID, Motion> motions = new ConcurrentHashMap<>();

    private static final class Motion {
        double latitude;
        double longitude;
        double headingDeg;
        double speedKmh;
        double odometerKm;
        double fuelPct = 85;
    }

    public GpsSimulatorJob(VehicleRepository vehicleRepository, TelemetryService telemetryService,
            JobLockService jobLockService, TransactionTemplate transactionTemplate, Clock clock,
            FleetsyncProperties properties) {
        this.vehicleRepository = vehicleRepository;
        this.telemetryService = telemetryService;
        this.jobLockService = jobLockService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.interval = properties.tracking().simulatorInterval();
        log.info("Simulador GPS activo: una lectura cada {} s por vehículo alquilado", interval.toSeconds());
    }

    @Scheduled(fixedDelayString = "${fleetsync.tracking.simulator-interval}", initialDelayString = "PT10S")
    public void run() {
        runNow();
    }

    @Override
    public String name() {
        return JOB_NAME;
    }

    @Override
    public boolean runNow() {
        return jobLockService.runWithLock(JOB_NAME, interval, this::tick);
    }

    void tick() {
        List<Vehicle> rented = transactionTemplate.execute(status -> {
            List<Vehicle> vehicles = vehicleRepository.findByStatusAndActiveTrue(VehicleStatus.ALQUILADO);
            vehicles.stream().filter(v -> v.getGpsDeviceId() == null).forEach(v -> {
                v.setGpsDeviceId("SIM-" + v.getPlate());
                log.info("Simulador GPS: dispositivo {} asignado a {}", v.getGpsDeviceId(), v.getPlate());
            });
            return vehicles;
        });
        motions.keySet().retainAll(rented.stream().map(Vehicle::getId).toList());
        Instant now = Instant.now(clock);
        for (Vehicle vehicle : rented) {
            try {
                telemetryService.ingest(next(vehicle, now));
            } catch (RuntimeException ex) {
                log.warn("Simulador GPS: lectura descartada para {}: {}", vehicle.getPlate(), ex.getMessage());
            }
        }
    }

    /** Paseo aleatorio continuo: cambia poco el rumbo y la velocidad y rebota en los límites de Lima. */
    private TelemetryReading next(Vehicle vehicle, Instant now) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Motion m = motions.computeIfAbsent(vehicle.getId(), id -> start(vehicle, random));

        m.speedKmh = clamp(m.speedKmh + random.nextDouble(-12, 12), 0, MAX_SPEED_KMH);
        m.headingDeg = (m.headingDeg + random.nextDouble(-25, 25) + 360) % 360;
        double distanceKm = m.speedKmh * interval.toMillis() / 3_600_000d;
        double[] moved = move(m, distanceKm);
        if (!inside(moved[0], moved[1])) {
            m.headingDeg = (m.headingDeg + 180) % 360;
            moved = move(m, distanceKm);
        }
        m.latitude = clamp(moved[0], MIN_LAT, MAX_LAT);
        m.longitude = clamp(moved[1], MIN_LNG, MAX_LNG);
        m.odometerKm += distanceKm;
        m.fuelPct = m.fuelPct - distanceKm * 0.08 < 10 ? 95 : m.fuelPct - distanceKm * 0.08;

        return new TelemetryReading(vehicle.getGpsDeviceId(),
                BigDecimal.valueOf(m.latitude).setScale(6, RoundingMode.HALF_UP),
                BigDecimal.valueOf(m.longitude).setScale(6, RoundingMode.HALF_UP),
                BigDecimal.valueOf(m.speedKmh).setScale(2, RoundingMode.HALF_UP),
                (short) Math.floor(m.headingDeg),
                (int) Math.floor(m.odometerKm),
                (short) Math.round(m.fuelPct),
                m.speedKmh > 0,
                now);
    }

    private static Motion start(Vehicle vehicle, ThreadLocalRandom random) {
        Motion m = new Motion();
        m.latitude = vehicle.getCurrentLatitude() != null ? vehicle.getCurrentLatitude().doubleValue()
                : random.nextDouble(-12.12, -12.0);
        m.longitude = vehicle.getCurrentLongitude() != null ? vehicle.getCurrentLongitude().doubleValue()
                : random.nextDouble(-77.08, -76.98);
        m.headingDeg = random.nextDouble(0, 360);
        m.speedKmh = random.nextDouble(15, 45);
        m.odometerKm = vehicle.getMileageKm() != null ? vehicle.getMileageKm() : 0;
        return m;
    }

    private static double[] move(Motion m, double distanceKm) {
        double radians = Math.toRadians(m.headingDeg);
        double lat = m.latitude + distanceKm * Math.cos(radians) / KM_PER_DEGREE;
        double lng = m.longitude + distanceKm * Math.sin(radians) / (KM_PER_DEGREE * Math.cos(Math.toRadians(m.latitude)));
        return new double[] { lat, lng };
    }

    private static boolean inside(double lat, double lng) {
        return lat >= MIN_LAT && lat <= MAX_LAT && lng >= MIN_LNG && lng <= MAX_LNG;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
