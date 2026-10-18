package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.FarmNotificationSettingsDTOs;
import com.poultry.backend.security.FarmSecurityContext;
import com.poultry.backend.service.FarmNotificationSettingService;
import com.poultry.backend.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping({"/api/v1/settings/notifications", "/api/v1/farm/notifications-settings", "/settings/notifications", "/farm/notifications-settings"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Farm Notification & Alert Settings", description = "Endpoints for viewing and configuring farm-specific notification automation and alert policies")
public class FarmNotificationSettingsController {

    private final FarmNotificationSettingService notificationSettingService;
    private final FarmSecurityContext farmSecurityContext;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get farm notification and alert settings", description = "Retrieves authoritative alert preferences, channels, timing, and UI defaults for the active farm")
    public ResponseEntity<ApiResponse<FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse>> getSettings(
            @RequestParam(required = false) Long farmId
    ) {
        Long authorizedFarmId = farmSecurityContext.resolveAuthorizedFarmId(farmId);
        log.info("REST request to fetch notification settings for farm ID: {}", authorizedFarmId);
        FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse response = notificationSettingService.getSettings(authorizedFarmId);
        return ResponseEntity.ok(ApiResponse.success(response, "Farm notification settings retrieved successfully"));
    }

    @PutMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Update farm notification and alert settings", description = "Allows Primary Owner to modify notification policies, delivery channels, timing, and UI presets.")
    public ResponseEntity<ApiResponse<FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse>> updateSettings(
            @RequestParam(required = false) Long farmId,
            @Valid @RequestBody FarmNotificationSettingsDTOs.UpdateFarmNotificationSettingsRequest request
    ) {
        Long authorizedFarmId = farmSecurityContext.resolveAuthorizedFarmId(farmId);
        String currentUserEmail = SecurityUtils.getCurrentUsername().orElse("SYSTEM");
        log.info("REST request to update notification settings for farm ID: {} by user: {}", authorizedFarmId, currentUserEmail);
        FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse response = notificationSettingService.updateSettings(authorizedFarmId, request, currentUserEmail);
        return ResponseEntity.ok(ApiResponse.success(response, "Notification and alert settings saved successfully"));
    }
}
