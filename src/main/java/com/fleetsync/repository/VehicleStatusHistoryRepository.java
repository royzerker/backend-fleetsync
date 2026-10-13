package com.fleetsync.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.VehicleStatusHistory;

public interface VehicleStatusHistoryRepository extends JpaRepository<VehicleStatusHistory, UUID> {

    @EntityGraph(attributePaths = "changedBy")
    Page<VehicleStatusHistory> findByVehicleId(UUID vehicleId, Pageable pageable);

    /** Último cambio hasta {@code at}: estado vigente al inicio de una ventana (PRD-07 HU-07-03). */
    Optional<VehicleStatusHistory> findFirstByVehicleIdAndChangedAtLessThanEqualOrderByChangedAtDesc(UUID vehicleId,
            Instant at);

    List<VehicleStatusHistory> findByVehicleIdAndChangedAtGreaterThanAndChangedAtLessThanOrderByChangedAtAsc(
            UUID vehicleId, Instant from, Instant to);
}
