package com.fleetsync.mapper;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.ClientResponses.ClientContractSummary;
import com.fleetsync.dto.response.ClientResponses.ClientDelinquency;
import com.fleetsync.dto.response.ClientResponses.ClientInvoiceSummary;
import com.fleetsync.dto.response.ClientResponses.ClientProfileResponse;
import com.fleetsync.dto.response.ClientResponses.ClientResponse;
import com.fleetsync.dto.response.ClientResponses.ClientSummaryResponse;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Contract;
import com.fleetsync.repository.projection.InvoiceBalance;

import lombok.RequiredArgsConstructor;

/** Conversión de clientes a DTOs. La morosidad llega calculada por {@code ClientDelinquencyService}. */
@Component
@RequiredArgsConstructor
public class ClientMapper {

    private final Clock clock;

    public ClientSummaryResponse toSummary(Client client, ClientDelinquency delinquency) {
        return new ClientSummaryResponse(
                client.getId(),
                client.getClientType(),
                client.getDocumentType(),
                client.getDocumentNumber(),
                client.getFullName(),
                client.getEmail(),
                client.getPhone(),
                client.getStatus(),
                delinquency.paymentStatus(),
                delinquency.overdueAmount(),
                delinquency.totalBalanceDue(),
                delinquency.maxDaysOverdue(),
                client.getUserAccount() != null);
    }

    public ClientResponse toResponse(Client client, ClientDelinquency delinquency) {
        return new ClientResponse(
                client.getId(),
                client.getClientType(),
                client.getDocumentType(),
                client.getDocumentNumber(),
                client.getFullName(),
                client.getEmail(),
                client.getPhone(),
                client.getAddress(),
                client.getDriverLicenseNumber(),
                client.getDriverLicenseExpiry(),
                client.hasValidLicenseUntil(LocalDate.now(clock)),
                client.getStatus(),
                client.getNotes(),
                client.getUserAccount() != null,
                delinquency,
                client.getCreatedAt(),
                client.getUpdatedAt());
    }

    public ClientProfileResponse toProfile(Client client) {
        return new ClientProfileResponse(
                client.getId(),
                client.getClientType(),
                client.getDocumentType(),
                client.getDocumentNumber(),
                client.getFullName(),
                client.getEmail(),
                client.getPhone(),
                client.getAddress(),
                client.getDriverLicenseNumber(),
                client.getDriverLicenseExpiry(),
                client.hasValidLicenseUntil(LocalDate.now(clock)));
    }

    /** Requiere vehículo, modelo y marca cargados. */
    public ClientContractSummary toSummary(Contract contract) {
        var vehicle = contract.getVehicle();
        return new ClientContractSummary(
                contract.getId(),
                contract.getContractNumber(),
                vehicle.getModel().getBrand().getName() + " " + vehicle.getModel().getName(),
                vehicle.getPlate(),
                contract.getStartDate(),
                contract.getEndDate(),
                contract.getStatus(),
                contract.getTotalAmount());
    }

    public ClientInvoiceSummary toSummary(InvoiceBalance invoice) {
        LocalDate today = LocalDate.now(clock);
        return new ClientInvoiceSummary(
                invoice.invoiceId(),
                invoice.invoiceNumber(),
                invoice.contractNumber(),
                invoice.issueDate(),
                invoice.dueDate(),
                invoice.totalAmount(),
                invoice.paidAmount(),
                invoice.balanceDue(),
                invoice.isOverdue(today) ? invoice.daysOverdue(today) : 0,
                invoice.status());
    }
}
