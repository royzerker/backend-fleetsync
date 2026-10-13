package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Medición periódica de un SLA; {@code compliant} lo calcula el service (RN-07-02). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "sla_compliance_record",
        uniqueConstraints = @UniqueConstraint(name = "uq_sla_compliance_record_period",
                columnNames = { "contract_sla_id", "period_start", "period_end" }),
        indexes = @Index(name = "idx_sla_compliance_record_compliant", columnList = "is_compliant, measured_at"))
public class SlaComplianceRecord extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_sla_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_sla_compliance_record_sla"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ContractSla contractSla;

    @Column(nullable = false)
    private LocalDate periodStart;

    @Column(nullable = false)
    private LocalDate periodEnd;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal measuredValue;

    @Column(name = "is_compliant", nullable = false)
    private boolean compliant;

    @Column(length = 255)
    private String notes;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant measuredAt;

    /**
     * Factura donde se aplicó el descuento por incumplimiento; una sola vez por
     * medición (RN-07-05). Columna nueva respecto al modelo lógico (CLAUDE.md §5.2).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "penalty_invoice_id", foreignKey = @ForeignKey(name = "fk_sla_compliance_record_invoice"))
    private Invoice penaltyInvoice;
}
