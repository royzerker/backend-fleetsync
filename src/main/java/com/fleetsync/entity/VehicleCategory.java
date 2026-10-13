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

/** Segmento comercial: SEDAN, SUV, PICKUP, VAN... (PRD-03 HU-03-01). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicle_category",
        uniqueConstraints = @UniqueConstraint(name = "uq_vehicle_category_code", columnNames = "code"))
public class VehicleCategory extends BaseEntity {

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(length = 255)
    private String description;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
