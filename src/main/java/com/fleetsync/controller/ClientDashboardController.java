package com.fleetsync.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.response.ContractResponses.ClientDashboardResponse;
import com.fleetsync.service.ContractService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "Portal: inicio")
@RestController
@RequestMapping("/api/v1/me/dashboard")
@RequiredArgsConstructor
public class ClientDashboardController {
    private final ContractService contractService;

    @Operation(summary = "Resumen del cliente", description = "Rol CLIENTE: vehículos activos, próximo pago y contratos vigentes.")
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping
    public ClientDashboardResponse get() {
        return contractService.myDashboard();
    }
}
