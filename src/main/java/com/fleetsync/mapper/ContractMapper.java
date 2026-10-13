package com.fleetsync.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.ContractResponses.ContractResponse;
import com.fleetsync.dto.response.ContractResponses.ContractSummaryResponse;
import com.fleetsync.dto.response.ContractResponses.InspectionResponse;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleInspection;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.service.billing.BillingCalculator;

/** Conversión de contratos. Requiere cliente y vehículo (con modelo y marca) cargados. */
@Component
public class ContractMapper {

    public ContractSummaryResponse toSummary(Contract contract, BigDecimal balanceDue) {
        Vehicle vehicle = contract.getVehicle();
        return new ContractSummaryResponse(
                contract.getId(),
                contract.getContractNumber(),
                vehicle.getId(),
                vehicleName(vehicle),
                vehicle.getPlate(),
                contract.getClient().getId(),
                contract.getClient().getFullName(),
                contract.getStartDate(),
                contract.getEndDate(),
                contract.getStatus(),
                contract.getApprovedAt() != null,
                contract.getTotalAmount(),
                balanceDue);
    }

    public ContractResponse toResponse(Contract contract, List<VehicleInspection> inspections, BigDecimal invoiced,
            BigDecimal balanceDue, LocalDate today) {
        Vehicle vehicle = contract.getVehicle();
        Client client = contract.getClient();
        boolean running = contract.getStatus() == ContractStatus.ACTIVO || contract.getStatus() == ContractStatus.VENCIDO;
        return new ContractResponse(
                contract.getId(),
                contract.getContractNumber(),
                contract.getStatus(),
                contract.getApprovedAt() != null,
                client.getId(),
                client.getFullName(),
                client.getDocumentType() + " " + client.getDocumentNumber(),
                vehicle.getId(),
                vehicleName(vehicle),
                vehicle.getPlate(),
                contract.getStartDate(),
                contract.getEndDate(),
                contract.getActualReturnDate(),
                BillingCalculator.rentalDays(contract.getStartDate(), contract.getEndDate()),
                running ? ChronoUnit.DAYS.between(today, contract.getEndDate()) : null,
                contract.getDailyRate(),
                contract.getTotalAmount(),
                contract.getDepositAmount(),
                contract.getBillingFrequency(),
                contract.getMileageLimitKm(),
                contract.getExtraKmRate(),
                contract.getCreatedBy() != null ? contract.getCreatedBy().getFullName() : null,
                contract.getApprovedBy() != null ? contract.getApprovedBy().getFullName() : null,
                contract.getApprovedAt(),
                contract.getCancellationReason(),
                contract.getCancelledAt(),
                contract.getNotes(),
                invoiced,
                balanceDue,
                inspections.stream().map(this::toResponse).toList(),
                contract.getVersion(),
                contract.getCreatedAt());
    }

    public InspectionResponse toResponse(VehicleInspection inspection) {
        return new InspectionResponse(
                inspection.getId(),
                inspection.getInspectionType(),
                inspection.getMileageKm(),
                inspection.getFuelLevelPct(),
                inspection.getExteriorCondition(),
                inspection.getInteriorCondition(),
                inspection.isDamagesFound(),
                inspection.getDamagesDescription(),
                inspection.getInspectedBy() != null ? inspection.getInspectedBy().getFullName() : null,
                inspection.getInspectedAt());
    }

    public static String vehicleName(Vehicle vehicle) {
        return vehicle.getModel().getBrand().getName() + " " + vehicle.getModel().getName();
    }
}
