package com.fleetsync.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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

import com.fleetsync.dto.request.SlaRequests.ComplianceFilter;
import com.fleetsync.dto.request.SlaRequests.ComplianceRecordCreateRequest;
import com.fleetsync.dto.request.SlaRequests.ContractSlaActiveRequest;
import com.fleetsync.dto.request.SlaRequests.ContractSlaCreateRequest;
import com.fleetsync.dto.request.SlaRequests.ContractSlaUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.SlaResponses.ComplianceRecordResponse;
import com.fleetsync.dto.response.SlaResponses.ComplianceSummaryResponse;
import com.fleetsync.dto.response.SlaResponses.ContractSlaResponse;
import com.fleetsync.dto.response.SlaResponses.SlaMetricResponse;
import com.fleetsync.service.SlaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Acuerdos de nivel de servicio (PRD-07). */
@Tag(name = "SLA")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SlaController {

    private final SlaService slaService;

    @Operation(summary = "Catálogo de métricas", description = "Permiso: sla.read.")
    @PreAuthorize("hasAuthority('sla.read')")
    @GetMapping("/sla-metrics")
    public List<SlaMetricResponse> metrics() {
        return slaService.metrics();
    }

    @Operation(summary = "SLA del contrato", description = "Permiso: sla.read o contract.read (el CLIENTE solo los de sus "
            + "contratos). Incluye la última medición.")
    @PreAuthorize("hasAnyAuthority('sla.read', 'contract.read')")
    @GetMapping("/contracts/{id}/slas")
    public List<ContractSlaResponse> forContract(@PathVariable UUID id) {
        return slaService.forContract(id);
    }

    @Operation(summary = "Agregar SLA al contrato", description = "Permiso: sla.manage. Contratos PENDIENTE o ACTIVO; "
            + "una métrica por contrato (409 SLA_METRIC_DUPLICATE).")
    @PreAuthorize("hasAuthority('sla.manage')")
    @PostMapping("/contracts/{id}/slas")
    @ResponseStatus(HttpStatus.CREATED)
    public ContractSlaResponse create(@PathVariable UUID id, @Valid @RequestBody ContractSlaCreateRequest request) {
        return slaService.create(id, request);
    }

    @Operation(summary = "Editar SLA", description = "Permiso: sla.manage. Solo sin mediciones (409 SLA_HAS_MEASUREMENTS).")
    @PreAuthorize("hasAuthority('sla.manage')")
    @PutMapping("/contract-slas/{slaId}")
    public ContractSlaResponse update(@PathVariable UUID slaId, @Valid @RequestBody ContractSlaUpdateRequest request) {
        return slaService.update(slaId, request);
    }

    @Operation(summary = "Activar o desactivar SLA", description = "Permiso: sla.manage. Inactivo = no se mide.")
    @PreAuthorize("hasAuthority('sla.manage')")
    @PatchMapping("/contract-slas/{slaId}/active")
    public ContractSlaResponse setActive(@PathVariable UUID slaId, @Valid @RequestBody ContractSlaActiveRequest request) {
        return slaService.setActive(slaId, request.active());
    }

    @Operation(summary = "Historial de mediciones del SLA", description = "Permiso: sla.read.")
    @PreAuthorize("hasAuthority('sla.read')")
    @GetMapping("/contract-slas/{slaId}/compliance-records")
    public List<ComplianceRecordResponse> records(@PathVariable UUID slaId) {
        return slaService.records(slaId);
    }

    @Operation(summary = "Registrar medición manual", description = "Permiso: sla.manage. Solo métricas sin fuente "
            + "automática (TIEMPO_REEMPLAZO, TIEMPO_RESPUESTA); el cumplimiento lo calcula el servidor.")
    @PreAuthorize("hasAuthority('sla.manage')")
    @PostMapping("/contract-slas/{slaId}/compliance-records")
    @ResponseStatus(HttpStatus.CREATED)
    public ComplianceRecordResponse recordManual(@PathVariable UUID slaId,
            @Valid @RequestBody ComplianceRecordCreateRequest request) {
        return slaService.recordManual(slaId, request);
    }

    @Operation(summary = "Mediciones (vista global)", description = "Permiso: sla.read. `from`/`to` sobre el fin del periodo.")
    @PreAuthorize("hasAuthority('sla.read')")
    @GetMapping("/sla/compliance-records")
    public PageResponse<ComplianceRecordResponse> search(
            @RequestParam(required = false) Boolean compliant,
            @RequestParam(required = false) String metricCode,
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) UUID contractId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "periodEnd", direction = Sort.Direction.DESC) Pageable pageable) {
        return slaService.search(new ComplianceFilter(compliant, metricCode, clientId, contractId, from, to), pageable);
    }

    @Operation(summary = "Indicadores de cumplimiento", description = "Permiso: sla.read. Mismos filtros que el listado.")
    @PreAuthorize("hasAuthority('sla.read')")
    @GetMapping("/sla/compliance-summary")
    public ComplianceSummaryResponse summary(
            @RequestParam(required = false) Boolean compliant,
            @RequestParam(required = false) String metricCode,
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) UUID contractId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return slaService.summary(new ComplianceFilter(compliant, metricCode, clientId, contractId, from, to));
    }

    @Operation(summary = "Eliminar medición manual", description = "Rol ADMINISTRADOR (RN-07-04). Auditado; no si su "
            + "descuento ya se aplicó (409 SLA_PENALTY_APPLIED).")
    @PreAuthorize("hasRole('ADMINISTRADOR') and hasAuthority('sla.manage')")
    @DeleteMapping("/sla/compliance-records/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRecord(@PathVariable UUID id) {
        slaService.deleteRecord(id);
    }
}
