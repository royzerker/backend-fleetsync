package com.fleetsync.controller;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.AlertRequests.AlertDismissRequest;
import com.fleetsync.dto.request.AlertRequests.AlertFilter;
import com.fleetsync.dto.response.AlertResponses.AlertResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.service.AlertService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Bandeja de alertas operativas (PRD-09 HU-09-03). */
@Tag(name = "Alertas")
@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alertService;

    @Operation(summary = "Listar alertas", description = "Permiso: alert.read. `from`/`to` filtran por fecha de la alerta.")
    @PreAuthorize("hasAuthority('alert.read')")
    @GetMapping
    public PageResponse<AlertResponse> list(
            @RequestParam(required = false) AlertStatus status,
            @RequestParam(required = false) AlertType type,
            @RequestParam(required = false) AlertSeverity severity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return alertService.search(new AlertFilter(status, type, severity, from, to), pageable);
    }

    @Operation(summary = "Ver alerta", description = "Permiso: alert.read.")
    @PreAuthorize("hasAuthority('alert.read')")
    @GetMapping("/{id}")
    public AlertResponse get(@PathVariable UUID id) {
        return alertService.get(id);
    }

    @Operation(summary = "Marcar como leída", description = "Permiso: alert.manage. Solo desde ABIERTA.")
    @PreAuthorize("hasAuthority('alert.manage')")
    @PostMapping("/{id}/read")
    public AlertResponse markRead(@PathVariable UUID id) {
        return alertService.markRead(id);
    }

    @Operation(summary = "Resolver", description = "Permiso: alert.manage. Registra quién y cuándo.")
    @PreAuthorize("hasAuthority('alert.manage')")
    @PostMapping("/{id}/resolve")
    public AlertResponse resolve(@PathVariable UUID id) {
        return alertService.resolve(id);
    }

    @Operation(summary = "Descartar", description = "Permiso: alert.manage. Motivo obligatorio (auditoría).")
    @PreAuthorize("hasAuthority('alert.manage')")
    @PostMapping("/{id}/dismiss")
    public AlertResponse dismiss(@PathVariable UUID id, @Valid @RequestBody AlertDismissRequest request) {
        return alertService.dismiss(id, request.reason());
    }
}
