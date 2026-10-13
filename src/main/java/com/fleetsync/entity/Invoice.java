package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.fleetsync.entity.enums.InvoiceDocumentType;
import com.fleetsync.entity.enums.InvoiceStatus;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Comprobante / cuenta por cobrar de un contrato (PRD-08). El saldo no se
 * almacena: se calcula con los pagos registrados (RN-08-12).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "invoice",
        uniqueConstraints = @UniqueConstraint(name = "uq_invoice_number",
                columnNames = { "series", "sequence_number" }),
        indexes = {
                @Index(name = "idx_invoice_contract", columnList = "contract_id"),
                @Index(name = "idx_invoice_status_due", columnList = "status, due_date"),
                @Index(name = "idx_invoice_issue_date", columnList = "issue_date")
        })
public class Invoice extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false, foreignKey = @ForeignKey(name = "fk_invoice_contract"))
    private Contract contract;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private InvoiceDocumentType documentType = InvoiceDocumentType.BOLETA;

    /** Ej. F001 / B001. */
    @Column(nullable = false, length = 4)
    private String series;

    @Column(nullable = false)
    private Integer sequenceNumber;

    @Column(nullable = false)
    private LocalDate issueDate;

    @Column(nullable = false)
    private LocalDate dueDate;

    private LocalDate billingPeriodStart;

    private LocalDate billingPeriodEnd;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** IGV. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, length = 3)
    private String currency = "PEN";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private InvoiceStatus status = InvoiceStatus.PENDIENTE;

    @Column(length = 255)
    private String notes;

    /**
     * Líneas del comprobante. Cascada PERSIST justificada (PRD-08 §7): las líneas se
     * crean siempre junto con la factura y no se editan después.
     */
    @Setter(AccessLevel.NONE)
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.PERSIST)
    // Cargos de mayor a menor y descuentos al final (el id es UUID aleatorio: no sirve para ordenar).
    @OrderBy("lineTotal DESC")
    private List<InvoiceItem> items = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Integer version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public void addItem(InvoiceItem item) {
        item.setInvoice(this);
        items.add(item);
    }

    /** Número visible, ej. {@code B001-00000889} (RN-08-02). */
    public String getInvoiceNumber() {
        return series + "-" + String.format("%08d", sequenceNumber);
    }
}
