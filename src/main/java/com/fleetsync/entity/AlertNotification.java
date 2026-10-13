package com.fleetsync.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.fleetsync.entity.enums.DeliveryStatus;
import com.fleetsync.entity.enums.NotificationChannel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Entrega de una alerta a un usuario por un canal; solo IN_APP en alcance (D-10). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "alert_notification",
        uniqueConstraints = @UniqueConstraint(name = "uq_alert_notification",
                columnNames = { "alert_id", "recipient_user_id", "channel" }),
        indexes = {
                @Index(name = "idx_alert_notification_recipient", columnList = "recipient_user_id, read_at"),
                @Index(name = "idx_alert_notification_status", columnList = "delivery_status")
        })
public class AlertNotification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alert_id", nullable = false, foreignKey = @ForeignKey(name = "fk_alert_notification_alert"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Alert alert;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_alert_notification_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private UserAccount recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private NotificationChannel channel = NotificationChannel.IN_APP;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DeliveryStatus deliveryStatus = DeliveryStatus.PENDIENTE;

    @Column(nullable = false)
    private Short attempts = 0;

    @Column(length = 255)
    private String errorMessage;

    private Instant sentAt;

    private Instant readAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
