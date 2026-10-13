package com.fleetsync.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.VehicleImage;

public interface VehicleImageRepository extends JpaRepository<VehicleImage, UUID> {

    List<VehicleImage> findByVehicleIdOrderBySortOrderAscCreatedAtAsc(UUID vehicleId);

    List<VehicleImage> findByVehicleIdInAndPrimaryTrue(Collection<UUID> vehicleIds);

    Optional<VehicleImage> findByIdAndVehicleId(UUID id, UUID vehicleId);

    long countByVehicleId(UUID vehicleId);
}
