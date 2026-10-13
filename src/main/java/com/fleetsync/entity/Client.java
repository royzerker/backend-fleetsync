package com.fleetsync.entity;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import com.fleetsync.entity.enums.ClientStatus;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.entity.enums.DocumentType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Persona o empresa arrendataria (PRD-02). Puede tener o no cuenta de
 * autoservicio. La morosidad no se almacena: se calcula desde las facturas.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "client",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_client_document", columnNames = { "document_type", "document_number" }),
                @UniqueConstraint(name = "uq_client_email", columnNames = "email"),
                @UniqueConstraint(name = "uq_client_user_account", columnNames = "user_account_id")
        },
        indexes = {
                @Index(name = "idx_client_full_name", columnList = "full_name"),
                @Index(name = "idx_client_status", columnList = "status")
        })
public class Client extends BaseEntity {

    /** Cuenta de autoservicio (rol CLIENTE); null si el cliente fue registrado por el personal. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_account_id", foreignKey = @ForeignKey(name = "fk_client_user_account"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private UserAccount userAccount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ClientType clientType = ClientType.PERSONA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private DocumentType documentType;

    @Column(nullable = false, length = 20)
    private String documentNumber;

    /** Nombre completo o razón social. */
    @Column(nullable = false, length = 150)
    private String fullName;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(length = 20)
    private String phone;

    @Column(length = 255)
    private String address;

    @Column(length = 20)
    private String driverLicenseNumber;

    private LocalDate driverLicenseExpiry;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ClientStatus status = ClientStatus.ACTIVO;

    @Column(length = 500)
    private String notes;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /** Licencia registrada y vigente hasta la fecha indicada (PRD-02 RN-02-04, HU-02-06). */
    public boolean hasValidLicenseUntil(LocalDate date) {
        return driverLicenseNumber != null && driverLicenseExpiry != null && !driverLicenseExpiry.isBefore(date);
    }
}
