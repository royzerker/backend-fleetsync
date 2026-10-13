package com.fleetsync.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.SlaMetric;

public interface SlaMetricRepository extends JpaRepository<SlaMetric, UUID> {
    Optional<SlaMetric> findByCode(String code);
}
