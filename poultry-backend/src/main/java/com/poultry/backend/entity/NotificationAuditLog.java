package com.poultry.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "notification_audit_logs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationAuditLog {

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

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType; // CREATED, POPUP_DISPLAYED, OPENED, ACTION_YES, ACTION_NO, ACTION_STILL_NOT_NOW, REMINDER_SENT, REMINDER_ACCEPTED, ESCALATED, RESOLVED, COMPLETED

    @Column(name = "event_description", columnDefinition = "TEXT")
    private String eventDescription;

    @CreationTimestamp
    @Column(name = "event_timestamp", nullable = false, updatable = false)
    private LocalDateTime eventTimestamp;

    @Column(name = "created_by", length = 100)
    private String createdBy;
}
