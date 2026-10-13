package com.fleetsync.repository.projection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.fleetsync.entity.enums.InvoiceStatus;

/**
 * Saldo de una factura: total − pagos REGISTRADO (PRD-08 RN-08-12). Reemplaza a
 * la vista {@code v_invoice_balance} del modelo lógico. El saldo nunca se guarda.
 */
public record InvoiceBalance(
        UUID invoiceId,
        UUID clientId,
        UUID contractId,
        String contractNumber,
        String series,
        Integer sequenceNumber,
        LocalDate issueDate,
        LocalDate dueDate,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        InvoiceStatus status) {

    public BigDecimal balanceDue() {
        return totalAmount.subtract(paidAmount);
    }

    public String invoiceNumber() {
        return series + "-" + String.format("%08d", sequenceNumber);
    }

    /** Vencida con saldo pendiente a la fecha indicada (no cuenta facturas anuladas). */
    public boolean isOverdue(LocalDate today) {
        return status != InvoiceStatus.ANULADA && balanceDue().signum() > 0 && dueDate.isBefore(today);
    }

    public long daysOverdue(LocalDate today) {
        return isOverdue(today) ? ChronoUnit.DAYS.between(dueDate, today) : 0;
    }
}
