package com.fleetsync.service;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.ClientRequests.ClientFilter;
import com.fleetsync.dto.request.ClientRequests.ClientProfileUpdateRequest;
import com.fleetsync.dto.request.ClientRequests.ClientSaveRequest;
import com.fleetsync.dto.request.ClientRequests.ClientStatusRequest;
import com.fleetsync.dto.response.ClientResponses.ClientContractSummary;
import com.fleetsync.dto.response.ClientResponses.ClientInvoiceSummary;
import com.fleetsync.dto.response.ClientResponses.ClientProfileResponse;
import com.fleetsync.dto.response.ClientResponses.ClientResponse;
import com.fleetsync.dto.response.ClientResponses.ClientSummaryResponse;
import com.fleetsync.dto.response.PageResponse;

/** Gestión de clientes (PRD-02). */
public interface ClientService {

    /** HU-02-01. Sin filtro de estado, los clientes INACTIVO no aparecen (HU-02-04). */
    PageResponse<ClientSummaryResponse> list(ClientFilter filter, Pageable pageable);

    ClientResponse get(UUID id);

    ClientResponse create(ClientSaveRequest request);

    ClientResponse update(UUID id, ClientSaveRequest request);

    ClientResponse changeStatus(UUID id, ClientStatusRequest request);

    List<ClientContractSummary> contracts(UUID id);

    List<ClientInvoiceSummary> invoices(UUID id);

    /** HU-02-06: cliente del usuario autenticado. */
    ClientProfileResponse myProfile();

    ClientProfileResponse updateMyProfile(ClientProfileUpdateRequest request);
}
