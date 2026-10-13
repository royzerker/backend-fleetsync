package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.MaintenanceType;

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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Mantenimiento programado o realizado (PRD-05). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "maintenance_record", indexes = {
        @Index(name = "idx_maintenance_record_vehicle", columnList = "vehicle_id, scheduled_date"),
        @Index(name = "idx_maintenance_record_status_date", columnList = "status, scheduled_date")
})
public class MaintenanceRecord extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_maintenance_record_vehicle"))
    private Vehicle vehicle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private MaintenanceType maintenanceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private MaintenanceStatus status = MaintenanceStatus.PROGRAMADO;

    @Column(nullable = false)
    private LocalDate scheduledDate;

    private Instant startedAt;

    private Instant completedAt;

    /** Kilometraje al momento del servicio. */
    private Integer mileageKm;

    private Integer nextServiceKm;

    @Column(length = 150)
    private String workshopName;

    @Column(precision = 12, scale = 2)
    private BigDecimal cost;

    @Column(length = 500)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id", foreignKey = @ForeignKey(name = "fk_maintenance_record_user"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private UserAccount createdBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
