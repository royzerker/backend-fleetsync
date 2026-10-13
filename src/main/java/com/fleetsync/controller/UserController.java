package com.fleetsync.controller;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

import com.fleetsync.dto.request.UserActiveRequest;
import com.fleetsync.dto.request.UserCreateRequest;
import com.fleetsync.dto.request.UserUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.PasswordResetLinkResponse;
import com.fleetsync.dto.response.UserResponse;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.security.UserPrincipal;
import com.fleetsync.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Usuarios internos (PRD-01 HU-01-07 y HU-01-08). */
@Tag(name = "Usuarios")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "Listar usuarios", description = "Permiso: user.read. Sin `role` excluye a los clientes.")
    @PreAuthorize("hasAuthority('user.read')")
    @GetMapping
    public PageResponse<UserResponse> list(
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String q,
            @PageableDefault(sort = "fullName", direction = Sort.Direction.ASC) Pageable pageable) {
        return userService.list(role, active, q, pageable);
    }

    @Operation(summary = "Ver usuario", description = "Permiso: user.read.")
    @PreAuthorize("hasAuthority('user.read')")
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable UUID id) {
        return userService.get(id);
    }

    @Operation(summary = "Crear usuario interno", description = "Permiso: user.create.")
    @PreAuthorize("hasAuthority('user.create')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody UserCreateRequest request) {
        return userService.create(request);
    }

    @Operation(summary = "Editar usuario", description = "Permiso: user.update. Nombre, teléfono y rol.")
    @PreAuthorize("hasAuthority('user.update')")
    @PutMapping("/{id}")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UserUpdateRequest request) {
        return userService.update(id, request);
    }

    @Operation(summary = "Activar o desactivar usuario", description = "Permiso: user.deactivate.")
    @PreAuthorize("hasAuthority('user.deactivate')")
    @PatchMapping("/{id}/active")
    public UserResponse setActive(@PathVariable UUID id, @Valid @RequestBody UserActiveRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return userService.setActive(id, request.active(), principal.id());
    }

    @Operation(summary = "Generar enlace de restablecimiento de contraseña",
            description = "Permiso: user.update. El enlace se muestra una sola vez y vence en 30 minutos.")
    @PreAuthorize("hasAuthority('user.update')")
    @PostMapping("/{id}/password-reset")
    @ResponseStatus(HttpStatus.CREATED)
    public PasswordResetLinkResponse createPasswordResetLink(@PathVariable UUID id) {
        return userService.createPasswordResetLink(id);
    }
}
