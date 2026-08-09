package com.poultry.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "reminder_histories")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReminderHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notification_id", nullable = false)
    private Long notificationId;

    @Column(name = "chicken_id", nullable = false)
    private Long chickenId;

    @Column(name = "hen_code", length = 50)
    private String henCode;

    @Column(name = "hen_name", length = 100)
    private String henName;

    @Column(name = "worker_email", length = 100)
    private String workerEmail;

    @Column(name = "worker_name", length = 100)
    private String workerName;

    @Column(name = "original_notification_time")
    private LocalDateTime originalNotificationTime;

    @Column(name = "reminder_time")
    private LocalDateTime reminderTime;

    @Column(name = "reminder_count", nullable = false)
    @Builder.Default
    private Integer reminderCount = 1;

    @Column(name = "selected_duration", length = 50)
    private String selectedDuration;

    @Column(name = "reminder_status", nullable = false, length = 50)
    private String reminderStatus; // CREATED, SENT, ACCEPTED, RESCHEDULED, IGNORED, ESCALATED, RESOLVED, COMPLETED, NO_EGG

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
