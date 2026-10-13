package com.fleetsync.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.VehicleBrand;
import com.fleetsync.entity.VehicleModel;

public interface VehicleModelRepository extends JpaRepository<VehicleModel, UUID> {

    Optional<VehicleModel> findByBrandAndNameIgnoreCase(VehicleBrand brand, String name);

    @EntityGraph(attributePaths = "brand")
    List<VehicleModel> findAllByOrderByNameAsc();

    @EntityGraph(attributePaths = "brand")
    List<VehicleModel> findByBrandIdOrderByNameAsc(UUID brandId);

    @EntityGraph(attributePaths = "brand")
    Optional<VehicleModel> findWithBrandById(UUID id);
}
