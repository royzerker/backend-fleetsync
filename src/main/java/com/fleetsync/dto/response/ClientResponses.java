package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.ClientPaymentStatus;
import com.fleetsync.entity.enums.ClientStatus;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.DocumentType;
import com.fleetsync.entity.enums.InvoiceStatus;

/** Respuestas del módulo de clientes (PRD-02). */
public final class ClientResponses {

    private ClientResponses() {
    }

    /** Situación de deuda calculada desde las facturas (RN-02-03). */
    public record ClientDelinquency(
            BigDecimal totalBalanceDue,
            BigDecimal overdueAmount,
            long maxDaysOverdue,
            ClientPaymentStatus paymentStatus) {
    }

    /** Fila del listado (Fig. 16, HU-02-01). */
    public record ClientSummaryResponse(
            UUID id,
            ClientType clientType,
            DocumentType documentType,
            String documentNumber,
            String fullName,
            String email,
            String phone,
            ClientStatus status,
            ClientPaymentStatus paymentStatus,
            BigDecimal overdueAmount,
            BigDecimal totalBalanceDue,
            long maxDaysOverdue,
            boolean hasAccount) {
    }

    /** Ficha del cliente (HU-02-05). */
    public record ClientResponse(
            UUID id,
            ClientType clientType,
            DocumentType documentType,
            String documentNumber,
            String fullName,
            String email,
            String phone,
            String address,
            String driverLicenseNumber,
            LocalDate driverLicenseExpiry,
            boolean licenseValid,
            ClientStatus status,
            String notes,
            boolean hasAccount,
            ClientDelinquency delinquency,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ClientContractSummary(
            UUID id,
            String contractNumber,
            String vehicleName,
            String plate,
            LocalDate startDate,
            LocalDate endDate,
            ContractStatus status,
            BigDecimal totalAmount) {
    }

    public record ClientInvoiceSummary(
            UUID id,
            String invoiceNumber,
            String contractNumber,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceDue,
            long daysOverdue,
            InvoiceStatus status) {
    }

    /** "Mi perfil" (HU-02-06). {@code profileComplete} = licencia registrada y vigente hoy. */
    public record ClientProfileResponse(
            UUID id,
            ClientType clientType,
            DocumentType documentType,
            String documentNumber,
            String fullName,
            String email,
            String phone,
            String address,
            String driverLicenseNumber,
            LocalDate driverLicenseExpiry,
            boolean profileComplete) {
    }
}
