package com.fleetsync.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.ClientRequests.ClientFilter;
import com.fleetsync.dto.request.ClientRequests.ClientSaveRequest;
import com.fleetsync.dto.request.ClientRequests.ClientStatusRequest;
import com.fleetsync.dto.response.ClientResponses.ClientContractSummary;
import com.fleetsync.dto.response.ClientResponses.ClientInvoiceSummary;
import com.fleetsync.dto.response.ClientResponses.ClientResponse;
import com.fleetsync.dto.response.ClientResponses.ClientSummaryResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.ClientPaymentStatus;
import com.fleetsync.entity.enums.ClientStatus;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.service.ClientService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Gestión de clientes por el personal (PRD-02 HU-02-01 a HU-02-05). */
@Tag(name = "Clientes")
@RestController
@RequestMapping("/api/v1/clients")
@RequiredArgsConstructor
public class ClientController {

    private final ClientService clientService;

    @Operation(summary = "Listar clientes", description = """
            Permiso: client.read. `q` busca por nombre o documento. Sin `status` se omiten los INACTIVO.
            Orden: `fullName`, `createdAt` u `overdueAmount`.""")
    @PreAuthorize("hasAuthority('client.read')")
    @GetMapping
    public PageResponse<ClientSummaryResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ClientStatus status,
            @RequestParam(required = false) ClientPaymentStatus paymentStatus,
            @RequestParam(required = false) ClientType clientType,
            @PageableDefault(sort = "fullName", direction = Sort.Direction.ASC) Pageable pageable) {
        return clientService.list(new ClientFilter(q, status, paymentStatus, clientType), pageable);
    }

    @Operation(summary = "Ver ficha del cliente", description = "Permiso: client.read. Incluye la morosidad calculada.")
    @PreAuthorize("hasAuthority('client.read')")
    @GetMapping("/{id}")
    public ClientResponse get(@PathVariable UUID id) {
        return clientService.get(id);
    }

    @Operation(summary = "Registrar cliente presencial", description = "Permiso: client.create. Se crea sin cuenta de acceso.")
    @PreAuthorize("hasAuthority('client.create')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClientResponse create(@Valid @RequestBody ClientSaveRequest request) {
        return clientService.create(request);
    }

    @Operation(summary = "Editar cliente", description = "Permiso: client.update. Cambiar el documento solo lo puede un ADMINISTRADOR.")
    @PreAuthorize("hasAuthority('client.update')")
    @PutMapping("/{id}")
    public ClientResponse update(@PathVariable UUID id, @Valid @RequestBody ClientSaveRequest request) {
        return clientService.update(id, request);
    }

    @Operation(summary = "Bloquear, desbloquear o inactivar", description = "Permiso: client.block. Motivo obligatorio.")
    @PreAuthorize("hasAuthority('client.block')")
    @PatchMapping("/{id}/status")
    public ClientResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody ClientStatusRequest request) {
        return clientService.changeStatus(id, request);
    }

    @Operation(summary = "Contratos del cliente", description = "Permisos: client.read y contract.read.")
    @PreAuthorize("hasAuthority('client.read') and hasAuthority('contract.read')")
    @GetMapping("/{id}/contracts")
    public List<ClientContractSummary> contracts(@PathVariable UUID id) {
        return clientService.contracts(id);
    }

    @Operation(summary = "Facturas del cliente con saldo", description = "Permisos: client.read e invoice.read.")
    @PreAuthorize("hasAuthority('client.read') and hasAuthority('invoice.read')")
    @GetMapping("/{id}/invoices")
    public List<ClientInvoiceSummary> invoices(@PathVariable UUID id) {
        return clientService.invoices(id);
    }
}
