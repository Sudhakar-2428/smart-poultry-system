package com.poultry.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "farm_notification_settings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FarmNotificationSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "farm_id", nullable = false, unique = true)
    private Long farmId;

    // --- Alert Categories ---
    @Column(name = "egg_collection_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean eggCollectionAlertsEnabled = true;

    @Column(name = "hatching_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean hatchingAlertsEnabled = true;

    @Column(name = "chick_growth_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean chickGrowthAlertsEnabled = true;

    @Column(name = "pairing_breeding_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean pairingBreedingAlertsEnabled = true;

    @Column(name = "health_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean healthAlertsEnabled = true;

    @Column(name = "feed_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean feedAlertsEnabled = true;

    @Column(name = "worker_permission_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean workerPermissionAlertsEnabled = true;

    @Column(name = "sales_payment_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean salesPaymentAlertsEnabled = true;

    @Column(name = "finance_inventory_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean financeInventoryAlertsEnabled = true;

    @Column(name = "reports_analytics_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean reportsAnalyticsAlertsEnabled = true;

    @Column(name = "system_security_alerts_enabled", nullable = false)
    @Builder.Default
    private Boolean systemSecurityAlertsEnabled = true;

    // --- Delivery Channels ---
    @Column(name = "in_app_channel_enabled", nullable = false)
    @Builder.Default
    private Boolean inAppChannelEnabled = true;

    @Column(name = "email_channel_enabled", nullable = false)
    @Builder.Default
    private Boolean emailChannelEnabled = true;

    @Column(name = "sms_channel_enabled", nullable = false)
    @Builder.Default
    private Boolean smsChannelEnabled = false;

    // --- Timing Configuration (Asia/Kolkata default) ---
    @Column(name = "egg_collection_reminder_time", nullable = false, length = 10)
    @Builder.Default
    private String eggCollectionReminderTime = "08:00";

    @Column(name = "egg_collection_second_reminder_time", nullable = false, length = 10)
    @Builder.Default
    private String eggCollectionSecondReminderTime = "14:00";

    @Column(name = "missed_collection_escalation_time", nullable = false, length = 10)
    @Builder.Default
    private String missedCollectionEscalationTime = "18:00";

    @Column(name = "eod_escalation_time", nullable = false, length = 10)
    @Builder.Default
    private String eodEscalationTime = "19:00";

    // --- Quiet Hours ---
    @Column(name = "quiet_hours_enabled", nullable = false)
    @Builder.Default
    private Boolean quietHoursEnabled = false;

    @Column(name = "quiet_hours_start", nullable = false, length = 10)
    @Builder.Default
    private String quietHoursStart = "22:00";

    @Column(name = "quiet_hours_end", nullable = false, length = 10)
    @Builder.Default
    private String quietHoursEnd = "06:00";

    @Column(name = "timezone", nullable = false, length = 50)
    @Builder.Default
    private String timezone = "Asia/Kolkata";

    // --- Recipient Selection ---
    @Column(name = "notify_workers", nullable = false)
    @Builder.Default
    private Boolean notifyWorkers = true;

    @Column(name = "notify_managers", nullable = false)
    @Builder.Default
    private Boolean notifyManagers = true;

    @Column(name = "notify_primary_owner", nullable = false)
    @Builder.Default
    private Boolean notifyPrimaryOwner = true;

    // --- Feed Alert Thresholds ---
    @Column(name = "feed_low_threshold_kg", nullable = false)
    @Builder.Default
    private Integer feedLowThresholdKg = 50;

    @Column(name = "feed_critical_threshold_kg", nullable = false)
    @Builder.Default
    private Integer feedCriticalThresholdKg = 20;

    // --- Automation & Escalation ---
    @Column(name = "auto_escalate_unread_hours", nullable = false)
    @Builder.Default
    private Integer autoEscalateUnreadHours = 24;

    @Column(name = "escalation_level", nullable = false, length = 50)
    @Builder.Default
    private String escalationLevel = "MANAGER_THEN_OWNER";

    // --- Farm UI Presets Defaults ---
    @Column(name = "theme", nullable = false, length = 20)
    @Builder.Default
    private String theme = "system";

    @Column(name = "language", nullable = false, length = 10)
    @Builder.Default
    private String language = "en";

    @Column(name = "date_format", nullable = false, length = 20)
    @Builder.Default
    private String dateFormat = "YYYY-MM-DD";

    @Column(name = "time_format", nullable = false, length = 10)
    @Builder.Default
    private String timeFormat = "24h";

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 255)
    private String updatedBy;
}
