package com.fleetsync.service.billing;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fleetsync.entity.enums.InvoiceStatus;

/** Estado de una factura según sus pagos (PRD-08 RN-08-06). */
public final class InvoiceStatusRules {

    private InvoiceStatusRules() {
    }

    public static InvoiceStatus statusFor(InvoiceStatus current, BigDecimal total, BigDecimal paid, LocalDate dueDate,
            LocalDate today) {
        if (current == InvoiceStatus.ANULADA) {
            return InvoiceStatus.ANULADA;
        }
        if (paid.compareTo(total) >= 0) {
            return InvoiceStatus.PAGADA;
        }
        if (dueDate.isBefore(today)) {
            return InvoiceStatus.VENCIDA;
        }
        return paid.signum() > 0 ? InvoiceStatus.PARCIAL : InvoiceStatus.PENDIENTE;
    }
}
