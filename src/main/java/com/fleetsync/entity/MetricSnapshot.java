package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;

import com.fleetsync.entity.enums.PeriodType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Valor histórico de un KPI para tendencias del dashboard (PRD-10 HU-10-03). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "metric_snapshot",
        uniqueConstraints = @UniqueConstraint(name = "uq_metric_snapshot_period",
                columnNames = { "metric_definition_id", "period_type", "period_start" }))
public class MetricSnapshot extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "metric_definition_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_metric_snapshot_definition"))
    private MetricDefinition metricDefinition;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PeriodType periodType = PeriodType.DIARIO;

    @Column(nullable = false)
    private LocalDate periodStart;

    @Column(nullable = false)
    private LocalDate periodEnd;

    @Column(nullable = false, precision = 14, scale = 4)
    private BigDecimal metricValue;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant calculatedAt;
}
