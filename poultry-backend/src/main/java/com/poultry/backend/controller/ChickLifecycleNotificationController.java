package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.ChickLifecycleNotificationDTOs;
import com.poultry.backend.service.ChickLifecycleNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chick-notifications")
@RequiredArgsConstructor
public class ChickLifecycleNotificationController {

    private final ChickLifecycleNotificationService notificationService;

    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<ChickLifecycleNotificationDTOs.ChickNotificationResponse>>> getActiveNotifications() {
        List<ChickLifecycleNotificationDTOs.ChickNotificationResponse> activeNotifs = notificationService.getActiveNotificationsForCurrentFarm();
        return ResponseEntity.ok(ApiResponse.success(activeNotifs, "Active chick lifecycle notifications retrieved successfully"));
    }

    @PostMapping("/{id}/dismiss")
    public ResponseEntity<ApiResponse<ChickLifecycleNotificationDTOs.ChickNotificationResponse>> dismissNotification(@PathVariable Long id) {
        ChickLifecycleNotificationDTOs.ChickNotificationResponse dismissed = notificationService.dismissNotification(id);
        return ResponseEntity.ok(ApiResponse.success(dismissed, "Notification dismissed for 5 minutes"));
    }

    @PostMapping("/{id}/resolve")
    public ResponseEntity<ApiResponse<ChickLifecycleNotificationDTOs.ChickNotificationResponse>> resolveNotification(@PathVariable Long id) {
        ChickLifecycleNotificationDTOs.ChickNotificationResponse resolved = notificationService.resolveNotification(id);
        return ResponseEntity.ok(ApiResponse.success(resolved, "Notification resolved"));
    }

    @PostMapping("/evaluate")
    public ResponseEntity<ApiResponse<String>> evaluateNotifications() {
        notificationService.evaluateAllLifecycleNotifications();
        return ResponseEntity.ok(ApiResponse.success("COMPLETED", "Chick lifecycle notifications evaluated successfully"));
    }
}
