package com.fleetsync.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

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

/** Cuenta que inicia sesión: personal interno y clientes (se evita el nombre "user"). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "user_account",
        uniqueConstraints = @UniqueConstraint(name = "uq_user_account_email", columnNames = "email"),
        indexes = @Index(name = "idx_user_account_role", columnList = "role_id"))
public class UserAccount extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false, foreignKey = @ForeignKey(name = "fk_user_account_role"))
    private Role role;

    /** Usuario de login; se guarda en minúsculas (RN-01-01). */
    @Column(nullable = false, length = 150)
    private String email;

    /** Hash BCrypt; nunca se expone ni se registra en logs. */
    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 150)
    private String fullName;

    @Column(length = 20)
    private String phone;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    private Instant lastLoginAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
