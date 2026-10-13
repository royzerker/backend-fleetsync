package com.fleetsync.entity;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;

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

/**
 * Alerta operativa (PRD-09). Referencia como máximo una entidad principal
 * mediante FK opcionales explícitas (RN-09-05), no de forma polimórfica.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "alert", indexes = {
        @Index(name = "idx_alert_status_created", columnList = "status, created_at"),
        @Index(name = "idx_alert_type_trigger", columnList = "alert_type, trigger_date")
})
public class Alert extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AlertType alertType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AlertSeverity severity = AlertSeverity.MEDIA;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", foreignKey = @ForeignKey(name = "fk_alert_vehicle"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contract_id", foreignKey = @ForeignKey(name = "fk_alert_contract"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Contract contract;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", foreignKey = @ForeignKey(name = "fk_alert_invoice"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "maintenance_record_id", foreignKey = @ForeignKey(name = "fk_alert_maintenance_record"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private MaintenanceRecord maintenanceRecord;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sla_compliance_record_id",
            foreignKey = @ForeignKey(name = "fk_alert_sla_compliance_record"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private SlaComplianceRecord slaComplianceRecord;

    /** Fecha del evento que origina la alerta. */
    @Column(nullable = false)
    private LocalDate triggerDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private AlertStatus status = AlertStatus.ABIERTA;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by_user_id", foreignKey = @ForeignKey(name = "fk_alert_resolved_by"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private UserAccount resolvedBy;

    private Instant resolvedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
