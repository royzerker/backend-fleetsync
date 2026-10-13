package com.fleetsync.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Catálogo de modelos por marca (PRD-03 HU-03-01). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicle_model",
        uniqueConstraints = @UniqueConstraint(name = "uq_vehicle_model_brand_name",
                columnNames = { "vehicle_brand_id", "name" }))
public class VehicleModel extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_brand_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vehicle_model_brand"))
    private VehicleBrand brand;

    @Column(nullable = false, length = 60)
    private String name;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
