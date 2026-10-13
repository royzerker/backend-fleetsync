package com.fleetsync.service;

import java.util.Collection;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.response.AlertResponses.NotificationResponse;
import com.fleetsync.dto.response.PageResponse;

/**
 * Notificaciones IN_APP del usuario autenticado (PRD-09 HU-09-02). Un usuario
 * solo ve y modifica las suyas: las ajenas responden 404 (RN-09-03).
 */
public interface UserNotificationService {

    PageResponse<NotificationResponse> myNotifications(boolean unreadOnly, Pageable pageable);

    long myUnreadCount();

    NotificationResponse markRead(UUID notificationId);

    /** @return cantidad de notificaciones marcadas */
    int markAllRead();

    /** Tras publicarlas por WebSocket: {@code ENVIADA} + {@code sent_at} (HU-09-01). */
    void markSent(Collection<UUID> notificationIds);
}
