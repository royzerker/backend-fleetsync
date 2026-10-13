package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.InvoiceItemType;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.PaymentStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Requests de facturas y pagos (PRD-08). */
public final class BillingRequests {

    private BillingRequests() {
    }

    /** Línea de factura manual: precio unitario con IGV incluido (HU-08-04). */
    public record InvoiceLineRequest(
            @NotNull InvoiceItemType itemType,
            @NotBlank @Size(max = 255) String description,
            @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal quantity,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 10, fraction = 2) BigDecimal unitPriceWithTax) {
    }

    public record InvoiceCreateRequest(
            @NotNull UUID contractId,
            @NotEmpty @Size(max = 20) List<@Valid @NotNull InvoiceLineRequest> items,
            @Size(max = 255) String notes) {
    }

    public record InvoiceFilter(
            String q,
            InvoiceStatus status,
            UUID clientId,
            UUID contractId,
            LocalDate from,
            LocalDate to,
            boolean withBalance,
            boolean overdueOnly) {
    }

    public record PaymentCreateRequest(
            @NotNull UUID invoiceId,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull LocalDate paymentDate,
            @NotNull PaymentMethod paymentMethod,
            @Size(max = 50) String operationReference,
            @Size(max = 255) String notes) {

        public PaymentCreateRequest {
            operationReference = operationReference == null || operationReference.isBlank() ? null : operationReference.trim();
        }
    }

    public record PaymentFilter(
            String q,
            PaymentStatus status,
            PaymentMethod method,
            UUID clientId,
            UUID invoiceId,
            LocalDate from,
            LocalDate to) {
    }
}
