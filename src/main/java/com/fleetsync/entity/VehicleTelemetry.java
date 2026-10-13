package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Lectura GPS (serie de tiempo, solo inserciones; PRD-04). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicle_telemetry",
        indexes = @Index(name = "idx_vehicle_telemetry_vehicle_time", columnList = "vehicle_id, recorded_at"))
public class VehicleTelemetry extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vehicle_telemetry_vehicle"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Vehicle vehicle;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(precision = 6, scale = 2)
    private BigDecimal speedKmh;

    /** Rumbo 0-359. */
    private Short headingDeg;

    private Integer odometerKm;

    private Short fuelLevelPct;

    private Boolean engineOn;

    /** Hora del dispositivo. */
    @Column(nullable = false)
    private Instant recordedAt;

    /** Hora de recepción en el servidor. */
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant receivedAt;
}
