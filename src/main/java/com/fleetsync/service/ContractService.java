package com.fleetsync.service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.ContractRequests.CancelRequest;
import com.fleetsync.dto.request.ContractRequests.ContractConditions;
import com.fleetsync.dto.request.ContractRequests.ContractCreateRequest;
import com.fleetsync.dto.request.ContractRequests.ContractFilter;
import com.fleetsync.dto.request.ContractRequests.ContractQuoteRequest;
import com.fleetsync.dto.request.ContractRequests.ContractUpdateRequest;
import com.fleetsync.dto.request.ContractRequests.DeliveryRequest;
import com.fleetsync.dto.request.ContractRequests.RentalRequestCreate;
import com.fleetsync.dto.request.ContractRequests.ReturnRequest;
import com.fleetsync.dto.response.ContractResponses.ClientDashboardResponse;
import com.fleetsync.dto.response.ContractResponses.ContractQuoteResponse;
import com.fleetsync.dto.response.ContractResponses.ContractResponse;
import com.fleetsync.dto.response.ContractResponses.ContractSummaryResponse;
import com.fleetsync.dto.response.ContractResponses.InspectionResponse;
import com.fleetsync.dto.response.ContractResponses.ReturnPreviewResponse;
import com.fleetsync.dto.response.PageResponse;

/** Ciclo de vida de los contratos (PRD-06). */
public interface ContractService {

    String VEHICLE_NOT_AVAILABLE = "VEHICLE_NOT_AVAILABLE";
    String VEHICLE_DOCUMENTS_EXPIRED = "VEHICLE_DOCUMENTS_EXPIRED";
    String INVALID_CONTRACT_DATES = "INVALID_CONTRACT_DATES";
    String CONTRACT_NOT_APPROVED = "CONTRACT_NOT_APPROVED";
    String DELIVERY_OUT_OF_WINDOW = "DELIVERY_OUT_OF_WINDOW";
    String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";
    String INVALID_MILEAGE = "INVALID_MILEAGE";
    String INVALID_RETURN_DATE = "INVALID_RETURN_DATE";
    String RETURN_INSPECTION_REQUIRED = "RETURN_INSPECTION_REQUIRED";
    String CONDITIONS_LOCKED = "CONDITIONS_LOCKED";

    // ------------------------------------------------------------------ consulta

    PageResponse<ContractSummaryResponse> list(ContractFilter filter, Pageable pageable);

    ContractResponse get(UUID id);

    List<InspectionResponse> inspections(UUID id);

    byte[] pdf(UUID id);

    ClientDashboardResponse myDashboard();

    ContractQuoteResponse quote(ContractQuoteRequest request);

    // ------------------------------------------------------------------ alta y aprobación

    ContractResponse request(RentalRequestCreate request);

    ContractResponse create(ContractCreateRequest request);

    ContractResponse update(UUID id, ContractUpdateRequest request);

    ContractResponse approve(UUID id, ContractConditions conditions);

    ContractResponse reject(UUID id, String reason);

    // ------------------------------------------------------------------ entrega, devolución y cancelación

    ContractResponse deliver(UUID id, DeliveryRequest request);

    /** Cargos que generaría la devolución, sin registrar nada (diálogo de confirmación). */
    ReturnPreviewResponse previewReturn(UUID id, ReturnRequest request);

    ContractResponse returnVehicle(UUID id, ReturnRequest request);

    ContractResponse cancel(UUID id, CancelRequest request);

    // ------------------------------------------------------------------ jobs (transacción propia por contrato)

    /** ACTIVO con {@code end_date} pasada → VENCIDO + alerta CONTRATO_VENCIDO. */
    boolean markExpired(UUID contractId, LocalDate today);

    /** PENDIENTE con {@code start_date} pasada → CANCELADO + alerta SOLICITUD_EXPIRADA. */
    boolean expireRequest(UUID contractId, LocalDate today);

    /** Alerta CONTRATO_POR_VENCER (idempotente). */
    boolean remindExpiry(UUID contractId);
}
