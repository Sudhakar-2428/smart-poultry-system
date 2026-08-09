package com.poultry.backend.service;

import com.poultry.backend.dto.EggNotificationDTOs;
import com.poultry.backend.entity.EggCollectionNotification;

import java.util.List;

public interface ReminderHistoryService {

    void logReminderEvent(
            EggCollectionNotification notification,
            String workerEmail,
            String workerName,
            String selectedDuration,
            String reminderStatus,
            String remarks);

    List<EggNotificationDTOs.ReminderHistoryResponse> getHistoryByNotificationId(Long notificationId);

    List<EggNotificationDTOs.ReminderHistoryResponse> getHistoryByChickenId(Long chickenId);

    List<EggNotificationDTOs.ReminderHistoryResponse> getHistoryByWorker(String workerEmail);

    List<EggNotificationDTOs.ReminderHistoryResponse> getAllHistory(String startDate, String endDate);

    EggNotificationDTOs.EscalationDashboardDTO getEscalationDashboard();

    EggNotificationDTOs.OwnerViewDTO getOwnerView();

    EggNotificationDTOs.WorkerViewDTO getWorkerView(String currentUser);

    byte[] exportReminderReport(String reportType, String format, String startDate, String endDate);
}
