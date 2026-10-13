package com.fleetsync.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;

import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.PaymentStatus;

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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Pago registrado contra una factura; un pago ANULADO se conserva y no suma al saldo (PRD-08). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "payment",
        uniqueConstraints = @UniqueConstraint(name = "uq_payment_receipt_number", columnNames = "receipt_number"),
        indexes = {
                @Index(name = "idx_payment_invoice", columnList = "invoice_id, status"),
                @Index(name = "idx_payment_date", columnList = "payment_date"),
                @Index(name = "idx_payment_registered_by", columnList = "registered_by_user_id")
        })
public class Payment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, foreignKey = @ForeignKey(name = "fk_payment_invoice"))
    private Invoice invoice;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private LocalDate paymentDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    /** Ej. REC-00234 (RN-08-10). */
    @Column(nullable = false, length = 30)
    private String receiptNumber;

    /** N° de operación bancaria / voucher. */
    @Column(length = 50)
    private String operationReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private PaymentStatus status = PaymentStatus.REGISTRADO;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registered_by_user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_registered_by"))
    private UserAccount registeredBy;

    @Column(length = 255)
    private String voidedReason;

    private Instant voidedAt;

    @Column(length = 255)
    private String notes;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
