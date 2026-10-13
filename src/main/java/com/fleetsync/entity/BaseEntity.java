package com.fleetsync.entity;

import java.util.UUID;

import org.hibernate.Hibernate;

import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;

/**
 * Superclase de todas las entidades: PK UUID (D-02) y {@code equals/hashCode}
 * basados en el id, seguros con proxies de Hibernate (CLAUDE.md §5).
 * Los timestamps se declaran en cada entidad porque varían según la tabla.
 */
@Getter
@MappedSuperclass
public abstract class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || Hibernate.getClass(this) != Hibernate.getClass(other)) {
            return false;
        }
        return id != null && id.equals(((BaseEntity) other).getId());
    }

    @Override
    public final int hashCode() {
        // Constante por clase: el id se asigna al persistir y no debe cambiar el hash.
        return Hibernate.getClass(this).hashCode();
    }

    @Override
    public String toString() {
        return Hibernate.getClass(this).getSimpleName() + "[id=" + id + "]";
    }
}
