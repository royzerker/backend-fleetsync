package com.fleetsync.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.fleetsync.entity.enums.InvoiceItemType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Línea del comprobante. {@code unitPrice} es neto (sin IGV) y puede ser
 * negativo en un DESCUENTO. {@code lineTotal} reemplaza a la columna generada
 * del modelo lógico y se calcula en Java (CLAUDE.md §5.2, RN-08-05).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "invoice_item", indexes = @Index(name = "idx_invoice_item_invoice", columnList = "invoice_id"))
public class InvoiceItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, foreignKey = @ForeignKey(name = "fk_invoice_item_invoice"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Invoice invoice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvoiceItemType itemType;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal quantity = BigDecimal.ONE;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Setter(AccessLevel.NONE)
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    @PrePersist
    @PreUpdate
    void calculateLineTotal() {
        lineTotal = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
    }
}
