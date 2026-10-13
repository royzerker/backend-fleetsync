package com.fleetsync.repository;

import com.fleetsync.entity.enums.PeriodType;
import java.util.List;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.MetricSnapshot;

public interface MetricSnapshotRepository extends JpaRepository<MetricSnapshot, UUID> {

    boolean existsByMetricDefinitionIdAndPeriodTypeAndPeriodStart(UUID metricDefinitionId, PeriodType periodType,
            LocalDate periodStart);

    List<MetricSnapshot> findByMetricDefinitionCodeAndPeriodTypeAndPeriodStartBetweenOrderByPeriodStart(String code,
            PeriodType periodType, LocalDate from, LocalDate to);

    List<MetricSnapshot> findByMetricDefinitionIdAndPeriodTypeAndPeriodStartBetween(UUID metricDefinitionId,
            PeriodType periodType, LocalDate from, LocalDate to);

    long countByPeriodTypeAndPeriodStart(PeriodType periodType, LocalDate periodStart);
}
