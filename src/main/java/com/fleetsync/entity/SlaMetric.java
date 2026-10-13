package com.fleetsync.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import com.fleetsync.entity.enums.ComparisonOperator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Catálogo de métricas de SLA (PRD-07 HU-07-01). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "sla_metric",
        uniqueConstraints = @UniqueConstraint(name = "uq_sla_metric_code", columnNames = "code"))
public class SlaMetric extends BaseEntity {

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 255)
    private String description;

    /** %, horas, minutos, eventos. */
    @Column(nullable = false, length = 20)
    private String unit;

    /** Cómo se cumple: medido &lt;operador&gt; umbral. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private ComparisonOperator comparisonOperator;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
