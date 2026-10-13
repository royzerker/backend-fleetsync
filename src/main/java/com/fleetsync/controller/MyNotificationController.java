package com.fleetsync.controller;

import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.response.AlertResponses.NotificationResponse;
import com.fleetsync.dto.response.AlertResponses.UnreadCountResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.service.UserNotificationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Notificaciones IN_APP del usuario autenticado (PRD-09 HU-09-02). */
@Tag(name = "Mis notificaciones")
@RestController
@RequestMapping("/api/v1/me/notifications")
@RequiredArgsConstructor
public class MyNotificationController {

    private final UserNotificationService notificationService;

    @Operation(summary = "Listar mis notificaciones", description = "Autenticado. Más recientes primero.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping
    public PageResponse<NotificationResponse> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return notificationService.myNotifications(unreadOnly, pageable);
    }

    @Operation(summary = "Contador de no leídas", description = "Autenticado. Se consulta al conectar el WebSocket.")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(notificationService.myUnreadCount());
    }

    @Operation(summary = "Marcar como leída", description = "Autenticado. Solo propias (404 si es ajena).")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/read")
    public NotificationResponse markRead(@PathVariable UUID id) {
        return notificationService.markRead(id);
    }

    @Operation(summary = "Marcar todas como leídas", description = "Autenticado.")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/read-all")
    public Map<String, Integer> markAllRead() {
        return Map.of("updated", notificationService.markAllRead());
    }
}
