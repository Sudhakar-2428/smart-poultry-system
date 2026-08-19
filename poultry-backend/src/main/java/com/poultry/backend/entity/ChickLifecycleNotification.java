package com.poultry.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "chick_lifecycle_notifications")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChickLifecycleNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "farm_id")
    private Long farmId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 50)
    private ChickLifecycleNotificationType notificationType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ChickLifecycleNotificationStatus status = ChickLifecycleNotificationStatus.ACTIVE;

    @Column(name = "hen_id")
    private Long henId;

    @Column(name = "chick_id")
    private Long chickId;

    @Column(name = "hatch_batch_id")
    private Long hatchBatchId;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "dismissed_at")
    private LocalDateTime dismissedAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;
}
