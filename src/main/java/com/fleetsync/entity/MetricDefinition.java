package com.fleetsync.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Catálogo de KPIs (PRD-10). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "metric_definition",
        uniqueConstraints = @UniqueConstraint(name = "uq_metric_definition_code", columnNames = "code"))
public class MetricDefinition extends BaseEntity {

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 255)
    private String description;

    @Column(nullable = false, length = 20)
    private String unit;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
