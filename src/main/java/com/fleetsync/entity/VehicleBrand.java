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

/** Catálogo de marcas (PRD-03 HU-03-01). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicle_brand",
        uniqueConstraints = @UniqueConstraint(name = "uq_vehicle_brand_name", columnNames = "name"))
public class VehicleBrand extends BaseEntity {

    @Column(nullable = false, length = 60)
    private String name;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
