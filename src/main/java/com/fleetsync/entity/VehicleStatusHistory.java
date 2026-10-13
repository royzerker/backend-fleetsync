package com.fleetsync.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Bitácora de cambios de estado operativo: quién, cuándo y por qué (RN-03-06). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicle_status_history",
        indexes = @Index(name = "idx_vehicle_status_history_vehicle", columnList = "vehicle_id, changed_at"))
public class VehicleStatusHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vehicle_status_history_vehicle"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Vehicle vehicle;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private VehicleStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VehicleStatus newStatus;

    @Column(length = 255)
    private String reason;

    /** null = cambio automático del sistema. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by_user_id", foreignKey = @ForeignKey(name = "fk_vehicle_status_history_user"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private UserAccount changedBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant changedAt;
}
