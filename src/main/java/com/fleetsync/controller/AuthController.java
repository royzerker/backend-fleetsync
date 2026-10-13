package com.fleetsync.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.ChangePasswordRequest;
import com.fleetsync.dto.request.LoginRequest;
import com.fleetsync.dto.request.RefreshTokenRequest;
import com.fleetsync.dto.request.RegisterRequest;
import com.fleetsync.dto.request.ResetPasswordRequest;
import com.fleetsync.dto.response.AuthResponse;
import com.fleetsync.dto.response.CurrentUserResponse;
import com.fleetsync.security.UserPrincipal;
import com.fleetsync.service.AuthService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Autenticación y sesión (PRD-01). register, login, refresh y reset-password son públicos. */
@Tag(name = "Autenticación")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Registrar cliente (público)", description = "HU-01-01. Crea la cuenta CLIENTE y su ficha de cliente.")
    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @Operation(summary = "Iniciar sesión (público)", description = "HU-01-02. Rate limit por IP y bloqueo por intentos fallidos.")
    @SecurityRequirements
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @Operation(summary = "Renovar sesión (público)", description = "HU-01-03. Rota el refresh token.")
    @SecurityRequirements
    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authService.refresh(request);
    }

    @Operation(summary = "Cerrar sesión", description = "HU-01-04. Requiere sesión iniciada.")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(principal, request);
    }

    @Operation(summary = "Usuario autenticado", description = "HU-01-05. Requiere sesión iniciada.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/me")
    public CurrentUserResponse me(@AuthenticationPrincipal UserPrincipal principal) {
        return authService.currentUser(principal);
    }

    @Operation(summary = "Cambiar mi contraseña", description = "HU-01-06. Cierra las demás sesiones y devuelve una nueva.")
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/me/password")
    public AuthResponse changePassword(@AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        return authService.changePassword(principal, request);
    }

    @Operation(summary = "Restablecer contraseña con enlace (público)", description = "HU-01-08.")
    @SecurityRequirements
    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
    }
}
