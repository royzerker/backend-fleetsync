package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.fleetsync.entity.enums.FuelType;
import com.fleetsync.entity.enums.Transmission;
import com.fleetsync.entity.enums.VehicleStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Unidad de la flota y su estado operativo actual (PRD-03). La última posición
 * conocida solo la actualiza el módulo de monitoreo (RN-03-08).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicle",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_vehicle_plate", columnNames = "plate"),
                @UniqueConstraint(name = "uq_vehicle_vin", columnNames = "vin"),
                @UniqueConstraint(name = "uq_vehicle_gps_device", columnNames = "gps_device_id")
        },
        indexes = {
                @Index(name = "idx_vehicle_status", columnList = "status, is_active"),
                @Index(name = "idx_vehicle_model", columnList = "vehicle_model_id"),
                @Index(name = "idx_vehicle_category", columnList = "vehicle_category_id")
        })
public class Vehicle extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_model_id", nullable = false, foreignKey = @ForeignKey(name = "fk_vehicle_model"))
    private VehicleModel model;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_category_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vehicle_category"))
    private VehicleCategory category;

    /** Placa peruana, ej. ABC-123 (RN-03-01). */
    @Column(nullable = false, length = 10)
    private String plate;

    @Column(length = 17)
    private String vin;

    @Column(nullable = false)
    private Short manufactureYear;

    @Column(length = 30)
    private String color;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private FuelType fuelType = FuelType.GASOLINA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Transmission transmission = Transmission.MANUAL;

    @Column(nullable = false)
    private Short seats = 5;

    @Column(nullable = false)
    private Integer mileageKm = 0;

    /** Tarifa diaria vigente en soles, IGV incluido. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal dailyRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VehicleStatus status = VehicleStatus.DISPONIBLE;

    /** IMEI / ID del dispositivo GPS. */
    @Column(length = 50)
    private String gpsDeviceId;

    @Column(precision = 9, scale = 6)
    private BigDecimal currentLatitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal currentLongitude;

    private Instant lastLocationAt;

    @Column(length = 50)
    private String insurancePolicy;

    private LocalDate insuranceExpiry;

    private LocalDate technicalReviewExpiry;

    private LocalDate soatExpiry;

    /** Baja lógica. */
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Version
    @Column(nullable = false)
    private Integer version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
