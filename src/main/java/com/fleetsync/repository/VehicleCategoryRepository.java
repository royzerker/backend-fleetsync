package com.fleetsync.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.VehicleCategory;

public interface VehicleCategoryRepository extends JpaRepository<VehicleCategory, UUID> {

    Optional<VehicleCategory> findByCode(String code);

    List<VehicleCategory> findAllByOrderByNameAsc();
}
