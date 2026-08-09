package com.poultry.backend.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class EggNotificationDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EggNotificationResponse {
        private Long id;
        private Long chickenId;
        private String henCode;
        private String henName;
        private String breed;
        private String photoUrl;
        private Integer henAgeInWeeks;
        private String currentBatchCode;
        private Integer currentEggCount;
        private LocalDate notificationDate;
        private String status; // PENDING, COMPLETED, NO_EGG, ESCALATED, OVERDUE, DISMISSED
        private String noEggReason;
        private Integer healthyEggs;
        private Integer brokenEggs;
        private Integer damagedEggs;
        private String remarks;
        private LocalDateTime rescheduledUntil;
        private Boolean isRescheduledActive;
        private Integer reminderCount;
        private String lastRescheduledBy;
        private Integer maxRemindersBeforeEscalation;
        private String assignedWorkerEmail;
        private LocalDateTime createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConfirmEggCollectionRequest {
        @NotNull(message = "Healthy eggs count is required")
        @Min(value = 0, message = "Healthy eggs count cannot be negative")
        private Integer healthyEggs;

        @Min(value = 0, message = "Broken eggs count cannot be negative")
        private Integer brokenEggs;

        @Min(value = 0, message = "Damaged eggs count cannot be negative")
        private Integer damagedEggs;

        private String remarks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NoEggReasonRequest {
        @NotBlank(message = "Reason is required")
        private String reason; // No Egg Today, Brooding, Sick, Stress, Low Feed Intake, Other

        private String remarks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RescheduleNotificationRequest {
        @NotNull(message = "Duration in minutes is required")
        @Min(value = 15, message = "Duration must be at least 15 minutes")
        private Integer durationMinutes; // 30, 60, 120, 180, 240, 300
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EggNotificationReportDTO {
        private String reportTitle;
        private Long totalNotifications;
        private Long pendingCount;
        private Long completedCount;
        private Long noEggCount;
        private Long escalatedCount;
        private List<EggNotificationResponse> notifications;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReminderHistoryResponse {
        private Long id;
        private Long notificationId;
        private Long chickenId;
        private String henCode;
        private String henName;
        private String workerEmail;
        private String workerName;
        private LocalDateTime originalNotificationTime;
        private LocalDateTime reminderTime;
        private Integer reminderCount;
        private String selectedDuration;
        private String reminderStatus;
        private String remarks;
        private LocalDateTime createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerEscalationStatDTO {
        private String workerName;
        private String workerEmail;
        private Long escalationCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EscalationDashboardDTO {
        private Long totalEscalatedToday;
        private List<WorkerEscalationStatDTO> workersWithMostEscalations;
        private EggNotificationResponse longestPendingNotification;
        private String longestPendingDuration;
        private Double averageReminderCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OverdueWorkerDTO {
        private String workerEmail;
        private String workerName;
        private Long overdueCount;
        private List<EggNotificationResponse> overdueTasks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PendingHenDTO {
        private Long chickenId;
        private String henCode;
        private String henName;
        private String breed;
        private String photoUrl;
        private Long notificationId;
        private LocalDateTime createdAt;
        private Integer reminderCount;
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerViewDTO {
        private List<OverdueWorkerDTO> workersWithOverdueResponses;
        private List<PendingHenDTO> pendingHens;
        private List<ReminderHistoryResponse> reminderHistory;
        private List<EggNotificationResponse> escalationStatus;
        private Long totalPendingHens;
        private Long totalOverdueWorkers;
        private Long totalActiveEscalations;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerViewDTO {
        private String workerEmail;
        private List<EggNotificationResponse> todaysReminders;
        private List<EggNotificationResponse> upcomingReminders;
        private List<EggNotificationResponse> missedReminders;
        private List<EggNotificationResponse> completedReminders;
        private Long totalToday;
        private Long totalUpcoming;
        private Long totalMissed;
        private Long totalCompleted;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReminderTimelineEventDTO {
        private Long id;
        private String title;
        private String description;
        private String eventType; // REMINDER_CREATED, REMINDER_SENT, REMINDER_ACCEPTED, REMINDER_RESCHEDULED, REMINDER_IGNORED, ESCALATED, RESOLVED
        private LocalDateTime timestamp;
        private String createdBy;
    }
}
