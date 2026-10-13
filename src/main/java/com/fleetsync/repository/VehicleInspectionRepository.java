package com.fleetsync.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.VehicleInspection;
import com.fleetsync.entity.enums.InspectionType;

public interface VehicleInspectionRepository extends JpaRepository<VehicleInspection, UUID> {

    boolean existsByContractAndInspectionType(Contract contract, InspectionType inspectionType);

    Optional<VehicleInspection> findByContractIdAndInspectionType(UUID contractId, InspectionType inspectionType);

    @EntityGraph(attributePaths = "inspectedBy")
    List<VehicleInspection> findByContractIdOrderByInspectedAtAsc(UUID contractId);
}
