package com.fleetsync.entity;

import java.time.Instant;

import com.fleetsync.entity.enums.InspectionType;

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

/** Acta de entrega o devolución; base de los cargos de cierre (PRD-06 RN-06-07). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicle_inspection",
        uniqueConstraints = @UniqueConstraint(name = "uq_vehicle_inspection_contract_type",
                columnNames = { "contract_id", "inspection_type" }))
public class VehicleInspection extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vehicle_inspection_contract"))
    private Contract contract;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private InspectionType inspectionType;

    @Column(nullable = false)
    private Integer mileageKm;

    @Column(nullable = false)
    private Short fuelLevelPct;

    @Column(length = 500)
    private String exteriorCondition;

    @Column(length = 500)
    private String interiorCondition;

    @Column(nullable = false)
    private boolean damagesFound = false;

    @Column(length = 500)
    private String damagesDescription;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inspected_by_user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vehicle_inspection_user"))
    private UserAccount inspectedBy;

    /** Se asigna en el service con el reloj de negocio (permite registrar la hora real del acta). */
    @Column(nullable = false)
    private Instant inspectedAt;
}
