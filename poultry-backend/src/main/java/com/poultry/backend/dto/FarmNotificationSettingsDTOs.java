package com.poultry.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.*;

import java.time.LocalDateTime;

public class FarmNotificationSettingsDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FarmNotificationSettingsResponse {
        private Long id;
        private Long farmId;

        // Alert Categories
        private Boolean eggCollectionAlertsEnabled;
        private Boolean hatchingAlertsEnabled;
        private Boolean chickGrowthAlertsEnabled;
        private Boolean pairingBreedingAlertsEnabled;
        private Boolean healthAlertsEnabled;
        private Boolean feedAlertsEnabled;
        private Boolean workerPermissionAlertsEnabled;
        private Boolean salesPaymentAlertsEnabled;
        private Boolean financeInventoryAlertsEnabled;
        private Boolean reportsAnalyticsAlertsEnabled;
        private Boolean systemSecurityAlertsEnabled;

        // Delivery Channels
        private Boolean inAppChannelEnabled;
        private Boolean emailChannelEnabled;
        private Boolean smsChannelEnabled;

        // Timing Configuration
        private String eggCollectionReminderTime;
        private String eggCollectionSecondReminderTime;
        private String missedCollectionEscalationTime;
        private String eodEscalationTime;

        // Quiet Hours
        private Boolean quietHoursEnabled;
        private String quietHoursStart;
        private String quietHoursEnd;
        private String timezone;

        // Recipient Selection
        private Boolean notifyWorkers;
        private Boolean notifyManagers;
        private Boolean notifyPrimaryOwner;

        // Feed Alert Thresholds
        private Integer feedLowThresholdKg;
        private Integer feedCriticalThresholdKg;

        // Automation & Escalation
        private Integer autoEscalateUnreadHours;
        private String escalationLevel;

        // Farm UI Presets Defaults
        private String theme;
        private String language;
        private String dateFormat;
        private String timeFormat;

        private LocalDateTime updatedAt;
        private String updatedBy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateFarmNotificationSettingsRequest {
        // Alert Categories
        private Boolean eggCollectionAlertsEnabled;
        private Boolean hatchingAlertsEnabled;
        private Boolean chickGrowthAlertsEnabled;
        private Boolean pairingBreedingAlertsEnabled;
        private Boolean healthAlertsEnabled;
        private Boolean feedAlertsEnabled;
        private Boolean workerPermissionAlertsEnabled;
        private Boolean salesPaymentAlertsEnabled;
        private Boolean financeInventoryAlertsEnabled;
        private Boolean reportsAnalyticsAlertsEnabled;
        private Boolean systemSecurityAlertsEnabled;

        // Delivery Channels
        private Boolean inAppChannelEnabled;
        private Boolean emailChannelEnabled;
        private Boolean smsChannelEnabled;

        // Timing Configuration (Format: HH:mm)
        @Pattern(regexp = "^([01]?[0-9]|2[0-3]):[0-5][0-9]$", message = "Egg collection reminder time must be in 24-hour format (HH:mm)")
        private String eggCollectionReminderTime;

        @Pattern(regexp = "^([01]?[0-9]|2[0-3]):[0-5][0-9]$", message = "Second reminder time must be in 24-hour format (HH:mm)")
        private String eggCollectionSecondReminderTime;

        @Pattern(regexp = "^([01]?[0-9]|2[0-3]):[0-5][0-9]$", message = "Missed collection escalation time must be in 24-hour format (HH:mm)")
        private String missedCollectionEscalationTime;

        @Pattern(regexp = "^([01]?[0-9]|2[0-3]):[0-5][0-9]$", message = "End of day escalation time must be in 24-hour format (HH:mm)")
        private String eodEscalationTime;

        // Quiet Hours
        private Boolean quietHoursEnabled;

        @Pattern(regexp = "^([01]?[0-9]|2[0-3]):[0-5][0-9]$", message = "Quiet hours start time must be in 24-hour format (HH:mm)")
        private String quietHoursStart;

        @Pattern(regexp = "^([01]?[0-9]|2[0-3]):[0-5][0-9]$", message = "Quiet hours end time must be in 24-hour format (HH:mm)")
        private String quietHoursEnd;

        private String timezone;

        // Recipient Selection
        private Boolean notifyWorkers;
        private Boolean notifyManagers;
        private Boolean notifyPrimaryOwner;

        // Feed Alert Thresholds
        @Min(value = 1, message = "Feed low threshold must be at least 1 kg")
        @Max(value = 10000, message = "Feed low threshold cannot exceed 10000 kg")
        private Integer feedLowThresholdKg;

        @Min(value = 1, message = "Feed critical threshold must be at least 1 kg")
        @Max(value = 5000, message = "Feed critical threshold cannot exceed 5000 kg")
        private Integer feedCriticalThresholdKg;

        // Automation & Escalation
        @Min(value = 1, message = "Auto escalation unread hours must be at least 1 hour")
        @Max(value = 168, message = "Auto escalation unread hours cannot exceed 168 hours (7 days)")
        private Integer autoEscalateUnreadHours;

        private String escalationLevel;

        // Farm UI Presets Defaults
        private String theme;
        private String language;
        private String dateFormat;
        private String timeFormat;
    }
}
