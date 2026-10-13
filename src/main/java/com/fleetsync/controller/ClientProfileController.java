package com.fleetsync.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.ClientRequests.ClientProfileUpdateRequest;
import com.fleetsync.dto.response.ClientResponses.ClientProfileResponse;
import com.fleetsync.service.ClientService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** "Mi perfil" del cliente autenticado (PRD-02 HU-02-06). */
@Tag(name = "Portal: mi perfil")
@RestController
@RequestMapping("/api/v1/me/client-profile")
@RequiredArgsConstructor
public class ClientProfileController {

    private final ClientService clientService;

    @Operation(summary = "Ver mi perfil de cliente", description = "Rol CLIENTE.")
    @PreAuthorize("hasRole('CLIENTE')")
    @GetMapping
    public ClientProfileResponse get() {
        return clientService.myProfile();
    }

    @Operation(summary = "Actualizar contacto y licencia", description = "Rol CLIENTE. Nombre y documento son de solo lectura.")
    @PreAuthorize("hasRole('CLIENTE')")
    @PutMapping
    public ClientProfileResponse update(@Valid @RequestBody ClientProfileUpdateRequest request) {
        return clientService.updateMyProfile(request);
    }
}
