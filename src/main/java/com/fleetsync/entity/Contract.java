package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;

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
 * Contrato de arrendamiento cliente ↔ vehículo (PRD-06). {@code dailyRate} es
 * un snapshot de la tarifa del vehículo al crearlo (RN-06-04).
 * {@code approvedAt} / {@code approvedBy} se agregaron en D-13.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "contract",
        uniqueConstraints = @UniqueConstraint(name = "uq_contract_number", columnNames = "contract_number"),
        indexes = {
                @Index(name = "idx_contract_client", columnList = "client_id, status"),
                @Index(name = "idx_contract_vehicle_dates", columnList = "vehicle_id, start_date, end_date"),
                @Index(name = "idx_contract_status_end", columnList = "status, end_date"),
                @Index(name = "idx_contract_created_by", columnList = "created_by_user_id")
        })
public class Contract extends BaseEntity {

    /** Ej. CTR-2026-000123 (RN-06-05). */
    @Column(nullable = false, length = 20)
    private String contractNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contract_client"))
    private Client client;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contract_vehicle"))
    private Vehicle vehicle;

    /** Operador o cuenta del cliente que registró el contrato (RN-06-09). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_contract_created_by"))
    private UserAccount createdBy;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    private LocalDate actualReturnDate;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal dailyRate;

    /** Monto pactado del periodo, IGV incluido. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    /** Garantía. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal depositAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private BillingFrequency billingFrequency = BillingFrequency.UNICA;

    /** Km incluidos; null = ilimitado. */
    private Integer mileageLimitKm;

    /** Cargo por km adicional. */
    @Column(precision = 12, scale = 2)
    private BigDecimal extraKmRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ContractStatus status = ContractStatus.PENDIENTE;

    /** Fecha de aprobación de la solicitud (D-13, RN-06-12). */
    private Instant approvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_user_id", foreignKey = @ForeignKey(name = "fk_contract_approved_by"))
    private UserAccount approvedBy;

    @Column(length = 255)
    private String cancellationReason;

    private Instant cancelledAt;

    /** Copia firmada escaneada (fuera de alcance por ahora, PRD-06 HU-06-11). */
    @Column(length = 500)
    private String documentUrl;

    @Column(length = 500)
    private String notes;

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
