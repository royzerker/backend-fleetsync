package com.fleetsync.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.VehicleBrand;

public interface VehicleBrandRepository extends JpaRepository<VehicleBrand, UUID> {

    Optional<VehicleBrand> findByNameIgnoreCase(String name);

    List<VehicleBrand> findAllByOrderByNameAsc();
}
