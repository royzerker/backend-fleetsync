package com.fleetsync.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.MetricDefinition;

public interface MetricDefinitionRepository extends JpaRepository<MetricDefinition, UUID> {
    Optional<MetricDefinition> findByCode(String code);
}
