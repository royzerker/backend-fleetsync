package com.fleetsync.controller;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.AuditLogFilter;
import com.fleetsync.dto.response.AuditLogResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.service.AuditService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Bitácora de auditoría (PRD-01 HU-01-10). */
@Tag(name = "Auditoría")
@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditService auditService;

    @Operation(summary = "Consultar auditoría", description = "Permiso: audit.read. Fechas en ISO-8601 (UTC).")
    @PreAuthorize("hasAuthority('audit.read')")
    @GetMapping
    public PageResponse<AuditLogResponse> search(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String entityName,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return auditService.search(new AuditLogFilter(userId, entityName, entityId, action, from, to), pageable);
    }
}
