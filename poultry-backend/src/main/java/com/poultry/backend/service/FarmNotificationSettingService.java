package com.poultry.backend.service;

import com.poultry.backend.dto.FarmNotificationSettingsDTOs;
import com.poultry.backend.entity.FarmNotificationSetting;

public interface FarmNotificationSettingService {
    FarmNotificationSetting getOrCreateSettingsEntity(Long farmId);
    FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse getSettings(Long farmId);
    FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse updateSettings(Long farmId, FarmNotificationSettingsDTOs.UpdateFarmNotificationSettingsRequest request, String currentUserEmail);
}
