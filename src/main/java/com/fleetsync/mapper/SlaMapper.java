package com.fleetsync.mapper;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.SlaResponses.ComplianceRecordResponse;
import com.fleetsync.dto.response.SlaResponses.ContractSlaResponse;
import com.fleetsync.dto.response.SlaResponses.PenaltyStatus;
import com.fleetsync.dto.response.SlaResponses.SlaMetricResponse;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.ContractSla;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.SlaComplianceRecord;
import com.fleetsync.entity.SlaMetric;
import com.fleetsync.service.sla.SlaCalculator;

/** Conversión de SLA. Requiere métrica y contrato (con cliente y vehículo) cargados. */
@Component
public class SlaMapper {

    public SlaMetricResponse toMetric(SlaMetric metric) {
        return new SlaMetricResponse(metric.getId(), metric.getCode(), metric.getName(), metric.getDescription(),
                metric.getUnit(), metric.getComparisonOperator(), metric.getComparisonOperator().symbol(),
                SlaCalculator.isAutomatic(metric.getCode()));
    }

    /** @param records mediciones del SLA, la más reciente primero */
    public ContractSlaResponse toContractSla(ContractSla sla, List<SlaComplianceRecord> records) {
        return new ContractSlaResponse(
                sla.getId(),
                sla.getContract().getId(),
                toMetric(sla.getSlaMetric()),
                sla.getThresholdValue(),
                sla.getMeasurementPeriod(),
                sla.getPenaltyPct(),
                sla.isActive(),
                records.size(),
                records.stream().filter(SlaComplianceRecord::isCompliant).count(),
                records.isEmpty() ? null : toRecord(records.getFirst()),
                sla.getCreatedAt());
    }

    public ComplianceRecordResponse toRecord(SlaComplianceRecord record) {
        ContractSla sla = record.getContractSla();
        Contract contract = sla.getContract();
        SlaMetric metric = sla.getSlaMetric();
        Invoice invoice = record.getPenaltyInvoice();
        BigDecimal penalty = penaltyAmount(record);
        PenaltyStatus penaltyStatus = penalty == null ? PenaltyStatus.NO_APLICA
                : invoice != null ? PenaltyStatus.APLICADA : PenaltyStatus.PENDIENTE;
        return new ComplianceRecordResponse(
                record.getId(),
                sla.getId(),
                contract.getId(),
                contract.getContractNumber(),
                contract.getClient().getId(),
                contract.getClient().getFullName(),
                contract.getVehicle().getPlate(),
                metric.getCode(),
                metric.getName(),
                metric.getUnit(),
                metric.getComparisonOperator().symbol(),
                sla.getThresholdValue(),
                record.getPeriodStart(),
                record.getPeriodEnd(),
                record.getMeasuredValue(),
                record.isCompliant(),
                record.getNotes(),
                !SlaCalculator.isAutomatic(metric.getCode()),
                record.getMeasuredAt(),
                penalty,
                penaltyStatus,
                invoice != null ? invoice.getId() : null,
                invoice != null ? invoice.getInvoiceNumber() : null);
    }

    /** Descuento con IGV de una medición incumplida; null si cumple o la penalidad es 0 (HU-07-05). */
    public static BigDecimal penaltyAmount(SlaComplianceRecord record) {
        ContractSla sla = record.getContractSla();
        if (record.isCompliant() || sla.getPenaltyPct().signum() <= 0) {
            return null;
        }
        return SlaCalculator.penalty(sla.getContract().getDailyRate(), record.getPeriodStart(), record.getPeriodEnd(),
                sla.getPenaltyPct());
    }
}
