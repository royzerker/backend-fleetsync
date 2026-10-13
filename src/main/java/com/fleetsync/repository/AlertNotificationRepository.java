package com.fleetsync.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.AlertNotification;
import com.fleetsync.entity.enums.DeliveryStatus;
import com.fleetsync.entity.enums.NotificationChannel;

public interface AlertNotificationRepository extends JpaRepository<AlertNotification, UUID> {

    @EntityGraph(attributePaths = "alert")
    Page<AlertNotification> findByRecipientIdAndChannel(UUID recipientId, NotificationChannel channel, Pageable pageable);

    @EntityGraph(attributePaths = "alert")
    Page<AlertNotification> findByRecipientIdAndChannelAndReadAtIsNull(UUID recipientId, NotificationChannel channel,
            Pageable pageable);

    long countByRecipientIdAndChannelAndReadAtIsNull(UUID recipientId, NotificationChannel channel);

    @EntityGraph(attributePaths = "alert")
    Optional<AlertNotification> findByIdAndRecipientId(UUID id, UUID recipientId);

    @EntityGraph(attributePaths = "alert")
    List<AlertNotification> findByRecipientIdAndChannelAndReadAtIsNull(UUID recipientId,
            NotificationChannel channel);

    @Modifying
    @Query("""
            update AlertNotification n set n.deliveryStatus = :status, n.sentAt = :sentAt,
                n.attempts = n.attempts + 1
            where n.id in :ids
            """)
    int markDelivered(Collection<UUID> ids, DeliveryStatus status, Instant sentAt);
}
