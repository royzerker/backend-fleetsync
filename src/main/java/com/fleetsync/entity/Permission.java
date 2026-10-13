package com.fleetsync.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Permiso {@code <recurso>.<acción>} (tabla nueva aprobada en D-03, PRD-01 §7). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "permission",
        uniqueConstraints = @UniqueConstraint(name = "uq_permission_code", columnNames = "code"))
public class Permission extends BaseEntity {

    @Column(nullable = false, length = 60)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 30)
    private String module;

    @Column(length = 255)
    private String description;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
