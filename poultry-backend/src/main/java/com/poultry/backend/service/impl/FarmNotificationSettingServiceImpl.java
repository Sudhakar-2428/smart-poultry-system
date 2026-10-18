package com.poultry.backend.service.impl;

import com.poultry.backend.dto.FarmNotificationSettingsDTOs;
import com.poultry.backend.entity.FarmMember;
import com.poultry.backend.entity.FarmNotificationSetting;
import com.poultry.backend.entity.FarmRole;
import com.poultry.backend.entity.MembershipStatus;
import com.poultry.backend.entity.Role;
import com.poultry.backend.entity.User;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmNotificationSettingRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.service.FarmNotificationSettingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmNotificationSettingServiceImpl implements FarmNotificationSettingService {

    private final FarmNotificationSettingRepository settingRepository;
    private final UserRepository userRepository;
    private final FarmMemberRepository farmMemberRepository;

    @Override
    @Transactional
    public FarmNotificationSetting getOrCreateSettingsEntity(Long farmId) {
        if (farmId == null) {
            farmId = 1L;
        }
        final Long effectiveFarmId = farmId;
        return settingRepository.findByFarmId(effectiveFarmId).orElseGet(() -> {
            log.info("Creating default FarmNotificationSetting for Farm ID: {}", effectiveFarmId);
            FarmNotificationSetting defaultSetting = FarmNotificationSetting.builder()
                    .farmId(effectiveFarmId)
                    .updatedAt(LocalDateTime.now())
                    .updatedBy("SYSTEM")
                    .build();
            return settingRepository.save(defaultSetting);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse getSettings(Long farmId) {
        FarmNotificationSetting entity = getOrCreateSettingsEntity(farmId);
        return mapToResponse(entity);
    }

    @Override
    @Transactional
    public FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse updateSettings(
            Long farmId,
            FarmNotificationSettingsDTOs.UpdateFarmNotificationSettingsRequest request,
            String currentUserEmail
    ) {
        validatePrimaryOwnerPermission(farmId, currentUserEmail);

        FarmNotificationSetting entity = getOrCreateSettingsEntity(farmId);

        // Update Alert Categories
        if (request.getEggCollectionAlertsEnabled() != null) entity.setEggCollectionAlertsEnabled(request.getEggCollectionAlertsEnabled());
        if (request.getHatchingAlertsEnabled() != null) entity.setHatchingAlertsEnabled(request.getHatchingAlertsEnabled());
        if (request.getChickGrowthAlertsEnabled() != null) entity.setChickGrowthAlertsEnabled(request.getChickGrowthAlertsEnabled());
        if (request.getPairingBreedingAlertsEnabled() != null) entity.setPairingBreedingAlertsEnabled(request.getPairingBreedingAlertsEnabled());
        if (request.getHealthAlertsEnabled() != null) entity.setHealthAlertsEnabled(request.getHealthAlertsEnabled());
        if (request.getFeedAlertsEnabled() != null) entity.setFeedAlertsEnabled(request.getFeedAlertsEnabled());
        if (request.getWorkerPermissionAlertsEnabled() != null) entity.setWorkerPermissionAlertsEnabled(request.getWorkerPermissionAlertsEnabled());
        if (request.getSalesPaymentAlertsEnabled() != null) entity.setSalesPaymentAlertsEnabled(request.getSalesPaymentAlertsEnabled());
        if (request.getFinanceInventoryAlertsEnabled() != null) entity.setFinanceInventoryAlertsEnabled(request.getFinanceInventoryAlertsEnabled());
        if (request.getReportsAnalyticsAlertsEnabled() != null) entity.setReportsAnalyticsAlertsEnabled(request.getReportsAnalyticsAlertsEnabled());
        if (request.getSystemSecurityAlertsEnabled() != null) entity.setSystemSecurityAlertsEnabled(request.getSystemSecurityAlertsEnabled());

        // Update Channels
        if (request.getInAppChannelEnabled() != null) entity.setInAppChannelEnabled(request.getInAppChannelEnabled());
        if (request.getEmailChannelEnabled() != null) entity.setEmailChannelEnabled(request.getEmailChannelEnabled());
        if (request.getSmsChannelEnabled() != null) entity.setSmsChannelEnabled(request.getSmsChannelEnabled());

        // Update Timing
        if (request.getEggCollectionReminderTime() != null && !request.getEggCollectionReminderTime().isBlank()) {
            entity.setEggCollectionReminderTime(request.getEggCollectionReminderTime().trim());
        }
        if (request.getEggCollectionSecondReminderTime() != null && !request.getEggCollectionSecondReminderTime().isBlank()) {
            entity.setEggCollectionSecondReminderTime(request.getEggCollectionSecondReminderTime().trim());
        }
        if (request.getMissedCollectionEscalationTime() != null && !request.getMissedCollectionEscalationTime().isBlank()) {
            entity.setMissedCollectionEscalationTime(request.getMissedCollectionEscalationTime().trim());
        }
        if (request.getEodEscalationTime() != null && !request.getEodEscalationTime().isBlank()) {
            entity.setEodEscalationTime(request.getEodEscalationTime().trim());
        }

        // Update Quiet Hours
        if (request.getQuietHoursEnabled() != null) entity.setQuietHoursEnabled(request.getQuietHoursEnabled());
        if (request.getQuietHoursStart() != null && !request.getQuietHoursStart().isBlank()) {
            entity.setQuietHoursStart(request.getQuietHoursStart().trim());
        }
        if (request.getQuietHoursEnd() != null && !request.getQuietHoursEnd().isBlank()) {
            entity.setQuietHoursEnd(request.getQuietHoursEnd().trim());
        }
        if (request.getTimezone() != null && !request.getTimezone().isBlank()) {
            entity.setTimezone(request.getTimezone().trim());
        }

        // Update Recipients
        if (request.getNotifyWorkers() != null) entity.setNotifyWorkers(request.getNotifyWorkers());
        if (request.getNotifyManagers() != null) entity.setNotifyManagers(request.getNotifyManagers());
        if (request.getNotifyPrimaryOwner() != null) entity.setNotifyPrimaryOwner(request.getNotifyPrimaryOwner());

        // Update Thresholds
        if (request.getFeedLowThresholdKg() != null) entity.setFeedLowThresholdKg(request.getFeedLowThresholdKg());
        if (request.getFeedCriticalThresholdKg() != null) entity.setFeedCriticalThresholdKg(request.getFeedCriticalThresholdKg());

        // Update Automation & Escalation
        if (request.getAutoEscalateUnreadHours() != null) entity.setAutoEscalateUnreadHours(request.getAutoEscalateUnreadHours());
        if (request.getEscalationLevel() != null && !request.getEscalationLevel().isBlank()) {
            entity.setEscalationLevel(request.getEscalationLevel().trim());
        }

        // Update UI Presets Defaults
        if (request.getTheme() != null && !request.getTheme().isBlank()) entity.setTheme(request.getTheme().trim());
        if (request.getLanguage() != null && !request.getLanguage().isBlank()) entity.setLanguage(request.getLanguage().trim());
        if (request.getDateFormat() != null && !request.getDateFormat().isBlank()) entity.setDateFormat(request.getDateFormat().trim());
        if (request.getTimeFormat() != null && !request.getTimeFormat().isBlank()) entity.setTimeFormat(request.getTimeFormat().trim());

        entity.setUpdatedAt(LocalDateTime.now());
        entity.setUpdatedBy(currentUserEmail != null ? currentUserEmail : "SYSTEM");

        FarmNotificationSetting saved = settingRepository.save(entity);
        log.info("Successfully updated FarmNotificationSetting for Farm ID: {} by user: {}", farmId, currentUserEmail);

        return mapToResponse(saved);
    }

    private void validatePrimaryOwnerPermission(Long farmId, String currentUserEmail) {
        if (currentUserEmail == null || "SYSTEM".equalsIgnoreCase(currentUserEmail)) {
            return;
        }

        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new NotFoundException("User not found: " + currentUserEmail));

        // System Admin or Super Admin bypass
        if (user.getRole() == Role.SUPER_ADMIN) {
            return;
        }

        // Primary Owner role on User entity
        if ("PRIMARY_OWNER".equalsIgnoreCase(user.getRole() != null ? user.getRole().name() : "")) {
            return;
        }

        // Farm-level membership authorization
        FarmMember membership = farmMemberRepository.findByFarmIdAndUserId(farmId, user.getId())
                .orElseThrow(() -> new AccessDeniedException("Access denied: You are not a member of Farm ID " + farmId));

        if (membership.getStatus() != MembershipStatus.APPROVED || membership.getRole() != FarmRole.PRIMARY_OWNER) {
            log.warn("Access Denied: User {} with role {} attempted to modify farm notification settings for Farm ID {}",
                    currentUserEmail, membership.getRole(), farmId);
            throw new AccessDeniedException("Access denied: Only PRIMARY_OWNER can modify farm notification and alert settings.");
        }
    }

    private FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse mapToResponse(FarmNotificationSetting entity) {
        return FarmNotificationSettingsDTOs.FarmNotificationSettingsResponse.builder()
                .id(entity.getId())
                .farmId(entity.getFarmId())
                .eggCollectionAlertsEnabled(entity.getEggCollectionAlertsEnabled())
                .hatchingAlertsEnabled(entity.getHatchingAlertsEnabled())
                .chickGrowthAlertsEnabled(entity.getChickGrowthAlertsEnabled())
                .pairingBreedingAlertsEnabled(entity.getPairingBreedingAlertsEnabled())
                .healthAlertsEnabled(entity.getHealthAlertsEnabled())
                .feedAlertsEnabled(entity.getFeedAlertsEnabled())
                .workerPermissionAlertsEnabled(entity.getWorkerPermissionAlertsEnabled())
                .salesPaymentAlertsEnabled(entity.getSalesPaymentAlertsEnabled())
                .financeInventoryAlertsEnabled(entity.getFinanceInventoryAlertsEnabled())
                .reportsAnalyticsAlertsEnabled(entity.getReportsAnalyticsAlertsEnabled())
                .systemSecurityAlertsEnabled(entity.getSystemSecurityAlertsEnabled())
                .inAppChannelEnabled(entity.getInAppChannelEnabled())
                .emailChannelEnabled(entity.getEmailChannelEnabled())
                .smsChannelEnabled(entity.getSmsChannelEnabled())
                .eggCollectionReminderTime(entity.getEggCollectionReminderTime())
                .eggCollectionSecondReminderTime(entity.getEggCollectionSecondReminderTime())
                .missedCollectionEscalationTime(entity.getMissedCollectionEscalationTime())
                .eodEscalationTime(entity.getEodEscalationTime())
                .quietHoursEnabled(entity.getQuietHoursEnabled())
                .quietHoursStart(entity.getQuietHoursStart())
                .quietHoursEnd(entity.getQuietHoursEnd())
                .timezone(entity.getTimezone())
                .notifyWorkers(entity.getNotifyWorkers())
                .notifyManagers(entity.getNotifyManagers())
                .notifyPrimaryOwner(entity.getNotifyPrimaryOwner())
                .feedLowThresholdKg(entity.getFeedLowThresholdKg())
                .feedCriticalThresholdKg(entity.getFeedCriticalThresholdKg())
                .autoEscalateUnreadHours(entity.getAutoEscalateUnreadHours())
                .escalationLevel(entity.getEscalationLevel())
                .theme(entity.getTheme())
                .language(entity.getLanguage())
                .dateFormat(entity.getDateFormat())
                .timeFormat(entity.getTimeFormat())
                .updatedAt(entity.getUpdatedAt())
                .updatedBy(entity.getUpdatedBy())
                .build();
    }
}
