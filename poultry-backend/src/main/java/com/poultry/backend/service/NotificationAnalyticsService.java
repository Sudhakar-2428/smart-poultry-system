package com.poultry.backend.service;

import com.poultry.backend.dto.NotificationAnalyticsDTOs;

import java.util.List;

public interface NotificationAnalyticsService {

    void recordOpenEvent(Long notificationId, String currentUser);

    void recordAuditEvent(Long notificationId, String eventType, String description, String createdBy);

    List<NotificationAnalyticsDTOs.NotificationHistoryItemDTO> getNotificationHistory(NotificationAnalyticsDTOs.FilterRequestDTO filter);

    List<NotificationAnalyticsDTOs.NotificationTimelineEventDTO> getNotificationTimeline(Long notificationId);

    NotificationAnalyticsDTOs.AdvancedAnalyticsSummaryDTO getAdvancedAnalytics(String startDate, String endDate);

    NotificationAnalyticsDTOs.OwnerAnalyticsDashboardDTO getOwnerAnalyticsDashboard(String startDate, String endDate);

    byte[] exportAnalyticsReport(String reportType, String format, NotificationAnalyticsDTOs.FilterRequestDTO filter);
}
