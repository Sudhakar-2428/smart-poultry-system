package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class NotificationAnalyticsDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationHistoryItemDTO {
        private Long notificationId;
        private Long chickenId;
        private String henPhotoUrl;
        private String henCode; // Registration Number
        private String henName;
        private String breed;
        private String assignedWorkerEmail;
        private String assignedWorkerName;
        private LocalDateTime notificationCreatedTime;
        private LocalDateTime firstOpenTime;
        private Double responseTimeMinutes;
        private String finalStatus;
        private LocalDateTime completionTime;
        private Integer escalationCount;
        private Integer reminderCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationTimelineEventDTO {
        private Long id;
        private Long notificationId;
        private String eventType; // CREATED, POPUP_DISPLAYED, OPENED, ACTION_YES, ACTION_NO, ACTION_STILL_NOT_NOW, REMINDER_SENT, REMINDER_ACCEPTED, ESCALATED, RESOLVED, COMPLETED
        private String eventDescription;
        private LocalDateTime eventTimestamp;
        private String createdBy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AdvancedAnalyticsSummaryDTO {
        private Double averageResponseTimeMinutes;
        private String fastestWorker;
        private Double fastestWorkerAvgMinutes;
        private String slowestWorker;
        private Double slowestWorkerAvgMinutes;
        private Integer highestReminderCount;
        private Double escalationPercentage;
        private Double dailyCompletionRate;
        private Double weeklyCompletionRate;
        private Double monthlyCompletionRate;
        private Double eggCollectionSuccessRate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendPointDTO {
        private String dateLabel; // "2026-08-01" or "Mon"
        private Double value;
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerPerformanceDTO {
        private String workerName;
        private String workerEmail;
        private Long totalAssigned;
        private Long totalCompleted;
        private Double averageResponseTimeMinutes;
        private Integer escalationsCount;
        private Double completionRate;
        private String performanceTag; // Top Performer, Needs Improvement, Moderate
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HeatmapCellDTO {
        private String dayOfWeek; // Mon, Tue, Wed, Thu, Fri, Sat, Sun
        private Integer hourOfDay; // 0..23
        private Long notificationCount;
        private String intensityLevel; // LOW, MEDIUM, HIGH, CRITICAL
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerAnalyticsDashboardDTO {
        private AdvancedAnalyticsSummaryDTO summaryMetrics;
        private List<TrendPointDTO> collectionCompletionTrend;
        private List<TrendPointDTO> reminderTrend;
        private List<TrendPointDTO> escalationTrend;
        private List<WorkerPerformanceDTO> workerComparison;
        private WorkerPerformanceDTO topPerformingWorker;
        private WorkerPerformanceDTO lowestPerformingWorker;
        private List<TrendPointDTO> pendingNotificationTrend;
        private List<HeatmapCellDTO> notificationHeatmap;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FilterRequestDTO {
        private String query;
        private String startDate;
        private String endDate;
        private String workerEmail;
        private String status;
        private Integer reminderCount;
        private Boolean escalated;
        private String breed;
    }
}
