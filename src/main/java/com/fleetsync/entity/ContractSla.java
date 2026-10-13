package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.fleetsync.entity.enums.MeasurementPeriod;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** SLA acordado en un contrato (PRD-07 HU-07-02). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "contract_sla",
        uniqueConstraints = @UniqueConstraint(name = "uq_contract_sla_metric",
                columnNames = { "contract_id", "sla_metric_id" }))
public class ContractSla extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contract_sla_contract"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Contract contract;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sla_metric_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contract_sla_metric"))
    private SlaMetric slaMetric;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal thresholdValue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private MeasurementPeriod measurementPeriod = MeasurementPeriod.MENSUAL;

    /** % de descuento por incumplimiento. */
    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal penaltyPct = BigDecimal.ZERO;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
