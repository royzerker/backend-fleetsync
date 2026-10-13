package com.fleetsync.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.ContractRequests.CancelRequest;
import com.fleetsync.dto.request.ContractRequests.ContractConditions;
import com.fleetsync.dto.request.ContractRequests.ContractCreateRequest;
import com.fleetsync.dto.request.ContractRequests.ContractFilter;
import com.fleetsync.dto.request.ContractRequests.ContractQuoteRequest;
import com.fleetsync.dto.request.ContractRequests.ContractUpdateRequest;
import com.fleetsync.dto.request.ContractRequests.DeliveryRequest;
import com.fleetsync.dto.request.ContractRequests.ReasonRequest;
import com.fleetsync.dto.request.ContractRequests.RentalRequestCreate;
import com.fleetsync.dto.request.ContractRequests.ReturnRequest;
import com.fleetsync.dto.response.BillingResponses.InvoiceSummaryResponse;
import com.fleetsync.dto.response.ContractResponses.ContractQuoteResponse;
import com.fleetsync.dto.response.ContractResponses.ContractResponse;
import com.fleetsync.dto.response.ContractResponses.ContractSummaryResponse;
import com.fleetsync.dto.response.ContractResponses.InspectionResponse;
import com.fleetsync.dto.response.ContractResponses.ReturnPreviewResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.service.ContractService;
import com.fleetsync.service.InvoiceService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Contratos, solicitudes y actas (PRD-06). CLIENTE: solo sus contratos (404 si es ajeno). */
@Tag(name = "Contratos")
@RestController
@RequestMapping("/api/v1/contracts")
@RequiredArgsConstructor
public class ContractController {

    private final ContractService contractService;
    private final InvoiceService invoiceService;

    @Operation(summary = "Listar contratos", description = """
            Permiso: contract.read. `q`: número, cliente, documento o placa. `from`/`to`: contratos que se cruzan
            con el rango. `pendingApproval=true`: solicitudes por aprobar. CLIENTE: solo los suyos.""")
    @PreAuthorize("hasAuthority('contract.read')")
    @GetMapping
    public PageResponse<ContractSummaryResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ContractStatus status,
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) UUID vehicleId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Boolean pendingApproval,
            @PageableDefault(size = 20, sort = "startDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return contractService.list(new ContractFilter(q, status, clientId, vehicleId, from, to, pendingApproval), pageable);
    }

    @Operation(summary = "Ver contrato", description = "Permiso: contract.read (CLIENTE: solo propio).")
    @PreAuthorize("hasAuthority('contract.read')")
    @GetMapping("/{id}")
    public ContractResponse get(@PathVariable UUID id) {
        return contractService.get(id);
    }

    @Operation(summary = "Cotizar", description = "Permiso: contract.request o contract.create. Sin efectos.")
    @PreAuthorize("hasAnyAuthority('contract.request', 'contract.create')")
    @PostMapping("/quote")
    public ContractQuoteResponse quote(@Valid @RequestBody ContractQuoteRequest request) {
        return contractService.quote(request);
    }

    @Operation(summary = "Solicitar alquiler (cliente)", description = "Permiso: contract.request. Queda PENDIENTE en revisión.")
    @PreAuthorize("hasAuthority('contract.request')")
    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public ContractResponse request(@Valid @RequestBody RentalRequestCreate request) {
        return contractService.request(request);
    }

    @Operation(summary = "Crear contrato (personal)", description = "Permiso: contract.create. Queda PENDIENTE y aprobado.")
    @PreAuthorize("hasAuthority('contract.create')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContractResponse create(@Valid @RequestBody ContractCreateRequest request) {
        return contractService.create(request);
    }

    @Operation(summary = "Editar notas o condiciones", description = "Permiso: contract.update. Condiciones solo en PENDIENTE.")
    @PreAuthorize("hasAuthority('contract.update')")
    @PatchMapping("/{id}")
    public ContractResponse update(@PathVariable UUID id, @Valid @RequestBody ContractUpdateRequest request) {
        return contractService.update(id, request);
    }

    @Operation(summary = "Aprobar solicitud", description = "Permiso: contract.approve. Body opcional con condiciones.")
    @PreAuthorize("hasAuthority('contract.approve')")
    @PostMapping("/{id}/approve")
    public ContractResponse approve(@PathVariable UUID id,
            @Valid @RequestBody(required = false) ContractConditions conditions) {
        return contractService.approve(id, conditions);
    }

    @Operation(summary = "Rechazar solicitud", description = "Permiso: contract.approve. Motivo obligatorio.")
    @PreAuthorize("hasAuthority('contract.approve')")
    @PostMapping("/{id}/reject")
    public ContractResponse reject(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return contractService.reject(id, request.reason());
    }

    @Operation(summary = "Entregar vehículo (acta de entrega)", description = "Permiso: contract.deliver. Emite la primera factura.")
    @PreAuthorize("hasAuthority('contract.deliver')")
    @PostMapping("/{id}/deliver")
    public ContractResponse deliver(@PathVariable UUID id, @Valid @RequestBody DeliveryRequest request) {
        return contractService.deliver(id, request);
    }

    @Operation(summary = "Vista previa de cargos de devolución", description = "Permiso: contract.return o contract.cancel. Sin efectos.")
    @PreAuthorize("hasAnyAuthority('contract.return', 'contract.cancel')")
    @PostMapping("/{id}/return/preview")
    public ReturnPreviewResponse previewReturn(@PathVariable UUID id, @Valid @RequestBody ReturnRequest request) {
        return contractService.previewReturn(id, request);
    }

    @Operation(summary = "Recibir vehículo (acta de devolución)", description = "Permiso: contract.return. Emite la factura de cierre si hay cargos.")
    @PreAuthorize("hasAuthority('contract.return')")
    @PostMapping("/{id}/return")
    public ContractResponse returnVehicle(@PathVariable UUID id, @Valid @RequestBody ReturnRequest request) {
        return contractService.returnVehicle(id, request);
    }

    @Operation(summary = "Cancelar", description = """
            Permiso: contract.cancel, o contract.request para la propia solicitud PENDIENTE. Un contrato ACTIVO exige
            `returnInspection` (terminación anticipada).""")
    @PreAuthorize("hasAnyAuthority('contract.cancel', 'contract.request')")
    @PostMapping("/{id}/cancel")
    public ContractResponse cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest request) {
        return contractService.cancel(id, request);
    }

    @Operation(summary = "Actas del contrato", description = "Permiso: contract.read.")
    @PreAuthorize("hasAuthority('contract.read')")
    @GetMapping("/{id}/inspections")
    public List<InspectionResponse> inspections(@PathVariable UUID id) {
        return contractService.inspections(id);
    }

    @Operation(summary = "Facturas del contrato", description = "Permiso: invoice.read (CLIENTE: solo propio).")
    @PreAuthorize("hasAuthority('invoice.read')")
    @GetMapping("/{id}/invoices")
    public List<InvoiceSummaryResponse> invoices(@PathVariable UUID id) {
        return invoiceService.forContract(id);
    }

    @Operation(summary = "PDF del contrato", description = "Permiso: contract.read. Se genera al vuelo.")
    @PreAuthorize("hasAuthority('contract.read')")
    @GetMapping(path = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        byte[] pdf = contractService.pdf(id);
        ContractResponse contract = contractService.get(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("contrato-" + contract.contractNumber() + ".pdf").build().toString())
                .body(pdf);
    }
}
