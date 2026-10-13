package com.fleetsync.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.SlaRequests.ComplianceFilter;
import com.fleetsync.dto.request.SlaRequests.ComplianceRecordCreateRequest;
import com.fleetsync.dto.request.SlaRequests.ContractSlaCreateRequest;
import com.fleetsync.dto.request.SlaRequests.ContractSlaUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.SlaResponses.ComplianceRecordResponse;
import com.fleetsync.dto.response.SlaResponses.ComplianceSummaryResponse;
import com.fleetsync.dto.response.SlaResponses.ContractSlaResponse;
import com.fleetsync.dto.response.SlaResponses.SlaMetricResponse;

/** SLA de contratos: definición, medición y cumplimiento (PRD-07). */
public interface SlaService {

    String SLA_METRIC_DUPLICATE = "SLA_METRIC_DUPLICATE";
    String SLA_HAS_MEASUREMENTS = "SLA_HAS_MEASUREMENTS";
    String SLA_INACTIVE = "SLA_INACTIVE";
    String SLA_METRIC_AUTOMATIC = "SLA_METRIC_AUTOMATIC";
    String SLA_MEASUREMENT_EXISTS = "SLA_MEASUREMENT_EXISTS";
    String SLA_PENALTY_APPLIED = "SLA_PENALTY_APPLIED";
    String INVALID_THRESHOLD = "INVALID_THRESHOLD";
    String INVALID_PERIOD = "INVALID_PERIOD";
    String INVALID_CONTRACT_STATUS = "INVALID_CONTRACT_STATUS";

    List<SlaMetricResponse> metrics();

    /** SLA del contrato con su última medición; el CLIENTE solo ve los de sus contratos (404 si es ajeno). */
    List<ContractSlaResponse> forContract(UUID contractId);

    ContractSlaResponse create(UUID contractId, ContractSlaCreateRequest request);

    ContractSlaResponse update(UUID slaId, ContractSlaUpdateRequest request);

    ContractSlaResponse setActive(UUID slaId, boolean active);

    List<ComplianceRecordResponse> records(UUID slaId);

    ComplianceRecordResponse recordManual(UUID slaId, ComplianceRecordCreateRequest request);

    /** Solo mediciones manuales sin descuento aplicado (RN-07-04). */
    void deleteRecord(UUID recordId);

    PageResponse<ComplianceRecordResponse> search(ComplianceFilter filter, Pageable pageable);

    ComplianceSummaryResponse summary(ComplianceFilter filter);

    /**
     * Mide los periodos cerrados hasta ayer que falten del SLA (HU-07-03).
     * Idempotente por (SLA, inicio, fin). Transacción propia.
     *
     * @return mediciones creadas
     */
    int measureDue(UUID slaId, LocalDate today);
}
