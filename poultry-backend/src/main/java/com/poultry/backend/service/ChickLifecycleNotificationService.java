package com.poultry.backend.service;

import com.poultry.backend.dto.ChickLifecycleNotificationDTOs;

import java.util.List;

public interface ChickLifecycleNotificationService {

    void evaluateAllLifecycleNotifications();

    List<ChickLifecycleNotificationDTOs.ChickNotificationResponse> getActiveNotificationsForCurrentFarm();

    ChickLifecycleNotificationDTOs.ChickNotificationResponse dismissNotification(Long id);

    ChickLifecycleNotificationDTOs.ChickNotificationResponse resolveNotification(Long id);
}
