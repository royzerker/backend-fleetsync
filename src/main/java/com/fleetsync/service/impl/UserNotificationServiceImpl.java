package com.fleetsync.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.response.AlertResponses.NotificationResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.Alert;
import com.fleetsync.entity.AlertNotification;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.DeliveryStatus;
import com.fleetsync.entity.enums.NotificationChannel;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.AlertMapper;
import com.fleetsync.repository.AlertNotificationRepository;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.security.UserPrincipal;
import com.fleetsync.service.AlertRouting;
import com.fleetsync.service.UserNotificationService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserNotificationServiceImpl implements UserNotificationService {

    private static final NotificationChannel IN_APP = NotificationChannel.IN_APP;

    private final AlertNotificationRepository notificationRepository;
    private final CurrentUserProvider currentUserProvider;
    private final AlertMapper mapper;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> myNotifications(boolean unreadOnly, Pageable pageable) {
        UUID userId = currentUserProvider.currentUserId();
        Page<AlertNotification> page = unreadOnly
                ? notificationRepository.findByRecipientIdAndChannelAndReadAtIsNull(userId, IN_APP, pageable)
                : notificationRepository.findByRecipientIdAndChannel(userId, IN_APP, pageable);
        return PageResponse.from(page, mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public long myUnreadCount() {
        return notificationRepository.countByRecipientIdAndChannelAndReadAtIsNull(currentUserProvider.currentUserId(), IN_APP);
    }

    @Override
    @Transactional
    public NotificationResponse markRead(UUID notificationId) {
        UserPrincipal user = currentUserProvider.get();
        AlertNotification notification = notificationRepository.findByIdAndRecipientId(notificationId, user.id())
                .orElseThrow(() -> ResourceNotFoundException.of("Notificación", notificationId));
        read(notification, user, Instant.now(clock));
        return mapper.toResponse(notification);
    }

    @Override
    @Transactional
    public int markAllRead() {
        UserPrincipal user = currentUserProvider.get();
        List<AlertNotification> unread = notificationRepository.findByRecipientIdAndChannelAndReadAtIsNull(user.id(), IN_APP);
        Instant now = Instant.now(clock);
        unread.forEach(notification -> read(notification, user, now));
        return unread.size();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSent(Collection<UUID> notificationIds) {
        if (!notificationIds.isEmpty()) {
            notificationRepository.markDelivered(notificationIds, DeliveryStatus.ENVIADA, Instant.now(clock));
        }
    }

    /** RN-09-04: las respuestas a una solicitud se resuelven cuando el cliente las lee. */
    private static void read(AlertNotification notification, UserPrincipal user, Instant now) {
        if (notification.getReadAt() != null) {
            return;
        }
        notification.setReadAt(now);
        Alert alert = notification.getAlert();
        if (user.role() == RoleCode.CLIENTE && AlertRouting.RESOLVED_ON_CLIENT_READ.contains(alert.getAlertType())
                && (alert.getStatus() == AlertStatus.ABIERTA || alert.getStatus() == AlertStatus.LEIDA)) {
            alert.setStatus(AlertStatus.RESUELTA);
            alert.setResolvedBy(null);
            alert.setResolvedAt(now);
        }
    }
}
