package com.fleetsync.service;

import java.util.Collection;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.response.AlertResponses.NotificationResponse;
import com.fleetsync.dto.response.PageResponse;

public interface UserNotificationService {
    PageResponse<NotificationResponse> myNotifications(boolean unreadOnly, Pageable pageable);

    long myUnreadCount();

    NotificationResponse markRead(UUID notificationId);

    int markAllRead();

    void markSent(Collection<UUID> notificationIds);
}
