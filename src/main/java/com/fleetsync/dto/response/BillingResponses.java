package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.InvoiceDocumentType;
import com.fleetsync.entity.enums.InvoiceItemType;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.PaymentStatus;

/** Respuestas de facturas y pagos (PRD-08). */
public final class BillingResponses {

    private BillingResponses() {
    }

    /** Fila de Facturas / CxC (HU-08-08). */
    public record InvoiceSummaryResponse(
            UUID id,
            String invoiceNumber,
            InvoiceDocumentType documentType,
            UUID contractId,
            String contractNumber,
            UUID clientId,
            String clientName,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceDue,
            long daysOverdue,
            InvoiceStatus status) {
    }

    public record InvoiceItemResponse(
            UUID id,
            InvoiceItemType itemType,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {
    }

    public record PaymentResponse(
            UUID id,
            UUID invoiceId,
            String invoiceNumber,
            String contractNumber,
            String clientName,
            BigDecimal amount,
            LocalDate paymentDate,
            PaymentMethod paymentMethod,
            String receiptNumber,
            String operationReference,
            PaymentStatus status,
            String registeredByName,
            String voidedReason,
            Instant voidedAt,
            String notes,
            Instant createdAt) {
    }

    public record InvoiceResponse(
            UUID id,
            String invoiceNumber,
            InvoiceDocumentType documentType,
            UUID contractId,
            String contractNumber,
            UUID clientId,
            String clientName,
            String clientDocument,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate billingPeriodStart,
            LocalDate billingPeriodEnd,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceDue,
            long daysOverdue,
            InvoiceStatus status,
            String notes,
            List<InvoiceItemResponse> items,
            List<PaymentResponse> payments,
            Instant createdAt) {
    }

    /** Totales del filtro actual para la cabecera de CxC. */
    public record InvoiceTotalsResponse(long count, BigDecimal billed, BigDecimal collected, BigDecimal balance,
            BigDecimal overdueBalance) {
    }
}
