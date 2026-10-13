package com.fleetsync.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.VehicleStatusHistory;

public interface VehicleStatusHistoryRepository extends JpaRepository<VehicleStatusHistory, UUID> {

    @EntityGraph(attributePaths = "changedBy")
    Page<VehicleStatusHistory> findByVehicleId(UUID vehicleId, Pageable pageable);
}
