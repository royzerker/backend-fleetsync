package com.fleetsync.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.VehicleTelemetry;

public interface VehicleTelemetryRepository extends JpaRepository<VehicleTelemetry, UUID> {
    long countByVehicleIdAndRecordedAtBetween(UUID vehicleId, Instant from, Instant to);

    interface RoutePointView {
        BigDecimal getLatitude();

        BigDecimal getLongitude();

        BigDecimal getSpeedKmh();

        Short getHeadingDeg();

        Instant getRecordedAt();
    }

    @Query(value = """
            select latitude, longitude, speed_kmh as speedKmh, heading_deg as headingDeg, recorded_at as recordedAt
            from (
                select t.latitude, t.longitude, t.speed_kmh, t.heading_deg, t.recorded_at,
                    row_number() over (order by t.recorded_at) as rn,
                    count(*) over () as total
                from vehicle_telemetry t
                where t.vehicle_id = :vehicleId and t.recorded_at between :from and :to
            ) s
            where (s.rn - 1) % :step = 0 or s.rn = s.total
            order by s.recorded_at
            """, nativeQuery = true)
    List<RoutePointView> findRouteSampled(UUID vehicleId, Instant from, Instant to, long step);

    @Modifying
    @Query(value = """
            delete from vehicle_telemetry where id in (
                select id from vehicle_telemetry where recorded_at < :cutoff limit :batchSize)
            """, nativeQuery = true)
    int deleteOlderThan(Instant cutoff, int batchSize);
}
