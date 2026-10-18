package com.poultry.backend.service.impl;

import com.poultry.backend.dto.LifecycleRulesDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import com.poultry.backend.security.FarmSecurityContext;
import com.poultry.backend.service.EmailService;
import com.poultry.backend.service.FarmLifecycleRulesService;
import com.poultry.backend.service.FarmSyncEventBroker;
import com.poultry.backend.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmLifecycleRulesServiceImpl implements FarmLifecycleRulesService {

    private final FarmLifecycleSettingRepository settingRepository;
    private final FarmSecurityContext farmSecurityContext;
    private final UserRepository userRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final com.poultry.backend.repository.BreedingPairRepository breedingPairRepository;
    private final com.poultry.backend.repository.IncubatorBatchRepository incubatorBatchRepository;
    private final ConfigurationAuditLogRepository auditLogRepository;
    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    private final FarmSyncEventBroker syncEventBroker;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    // High-performance thread-safe cache by farmId
    private final ConcurrentHashMap<Long, FarmLifecycleSetting> rulesCache = new ConcurrentHashMap<>();

    private Long resolveFarmId(Long farmId) {
        Long resolved = farmSecurityContext.resolveAuthorizedFarmId(farmId);
        return resolved != null ? resolved : 1L;
    }

    private User getCurrentUser() {
        String username = SecurityUtils.getCurrentUsername().orElse(null);
        if (username == null || "SYSTEM".equalsIgnoreCase(username)) {
            return null;
        }
        return userRepository.findByEmail(username).orElse(null);
    }

    private boolean isUserPrimaryOwner(Long farmId, User user) {
        if (user == null) return false;
        if (user.getRole() == Role.SUPER_ADMIN || SecurityUtils.hasRole("SUPER_ADMIN")) {
            return true;
        }
        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        return memberships.stream().anyMatch(m ->
                m.getFarm() != null && m.getFarm().getId().equals(farmId)
                        && m.getStatus() == MembershipStatus.APPROVED
                        && m.getRole() == FarmRole.PRIMARY_OWNER);
    }

    private boolean isUserAuthorizedForLifecycle(Long farmId, User user) {
        if (user == null) {
            String username = SecurityUtils.getCurrentUsername().orElse(null);
            return "SYSTEM".equalsIgnoreCase(username);
        }
        if (user.getRole() == Role.SUPER_ADMIN || SecurityUtils.hasRole("SUPER_ADMIN") || SecurityUtils.hasRole("ADMIN")) {
            return true;
        }

        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        return memberships.stream().anyMatch(m ->
                m.getFarm() != null && m.getFarm().getId().equals(farmId)
                        && m.getStatus() == MembershipStatus.APPROVED
                        && (m.getRole() == FarmRole.PRIMARY_OWNER
                        || m.getRole() == FarmRole.CO_OWNER
                        || Boolean.TRUE.equals(m.getCanManageLifecycleSettings())));
    }

    @Override
    @Transactional
    public FarmLifecycleSetting getEffectiveRules(Long farmId) {
        Long resolvedFarmId = resolveFarmId(farmId);

        // Check local cache first
        FarmLifecycleSetting cached = rulesCache.get(resolvedFarmId);
        if (cached != null) {
            return cached;
        }

        // Check database or create defaults
        FarmLifecycleSetting setting = settingRepository.findByFarmId(resolvedFarmId)
                .orElseGet(() -> {
                    log.info("No custom lifecycle rules found for Farm ID {}. Initializing defaults.", resolvedFarmId);
                    FarmLifecycleSetting defaultSetting = FarmLifecycleSetting.createDefault(resolvedFarmId);
                    try {
                        return settingRepository.save(defaultSetting);
                    } catch (Exception e) {
                        log.warn("Default lifecycle setting already created concurrently for Farm ID {}: {}", resolvedFarmId, e.getMessage());
                        return settingRepository.findByFarmId(resolvedFarmId).orElse(defaultSetting);
                    }
                });

        rulesCache.put(resolvedFarmId, setting);
        return setting;
    }

    @Override
    @Transactional(readOnly = true)
    public LifecycleRulesDTOs.FarmLifecycleRulesResponse getRulesResponse(Long explicitFarmId) {
        Long farmId = resolveFarmId(explicitFarmId);
        FarmLifecycleSetting setting = getEffectiveRules(farmId);
        User user = getCurrentUser();
        boolean isEditable = isUserAuthorizedForLifecycle(farmId, user);

        return toResponse(setting, isEditable);
    }

    @Override
    @Transactional
    public LifecycleRulesDTOs.FarmLifecycleRulesResponse updateRules(
            Long explicitFarmId,
            LifecycleRulesDTOs.UpdateFarmLifecycleRulesRequest request
    ) {
        Long farmId = resolveFarmId(explicitFarmId);
        User user = getCurrentUser();

        // Authorization check: Primary Owner OR delegated manager with canManageLifecycleSettings
        if (!isUserAuthorizedForLifecycle(farmId, user)) {
            String currentUser = SecurityUtils.getCurrentUsername().orElse("Unknown");
            log.warn("Access Denied: User '{}' does not have permission to modify lifecycle rules for Farm ID {}.", currentUser, farmId);
            throw new AccessDeniedException("Access Denied: Only the Primary Owner or an authorized Farm Manager can modify farm lifecycle rules.");
        }

        // Logical validations across settings
        if (request.getHatchingAutoCompletionDays() < request.getEggIncubationDays()) {
            throw new ValidationException("Hatching Auto-Completion (" + request.getHatchingAutoCompletionDays() +
                    " days) must be greater than or equal to Egg Incubation Period (" + request.getEggIncubationDays() + " days).");
        }

        if (request.getChickSeparationDays() < request.getBrooderDays()) {
            throw new ValidationException("Chick Separation Eligibility (" + request.getChickSeparationDays() +
                    " days) must be greater than or equal to Brooder Period (" + request.getBrooderDays() + " days).");
        }

        if (request.getChickGrowthDays() < request.getChickSeparationDays()) {
            throw new ValidationException("Chick Growth Period (" + request.getChickGrowthDays() +
                    " days) must be greater than or equal to Chick Separation Eligibility (" + request.getChickSeparationDays() + " days).");
        }

        if (request.getAdultTransitionDays() < request.getChickGrowthDays()) {
            throw new ValidationException("Adult Transition Age (" + request.getAdultTransitionDays() +
                    " days) must be greater than or equal to Chick Growth Period (" + request.getChickGrowthDays() + " days).");
        }

        if (request.getMinimumPairingAgeDays() < request.getAdultTransitionDays()) {
            throw new ValidationException("Minimum Pairing Age (" + request.getMinimumPairingAgeDays() +
                    " days) must be greater than or equal to Adult Transition Age (" + request.getAdultTransitionDays() + " days).");
        }

        FarmLifecycleSetting setting = settingRepository.findByFarmId(farmId)
                .orElseGet(() -> FarmLifecycleSetting.builder().farmId(farmId).build());

        String username = SecurityUtils.getCurrentUsername().orElse("SYSTEM");

        // Compute list of diffs for audit log & owner notification
        List<String> diffs = new ArrayList<>();
        checkDiff(diffs, "Egg Incubation Period", setting.getEggIncubationDays(), request.getEggIncubationDays(), "days");
        checkDiff(diffs, "Hatching Auto-Completion", setting.getHatchingAutoCompletionDays(), request.getHatchingAutoCompletionDays(), "days");
        checkDiff(diffs, "Chick Separation Eligibility", setting.getChickSeparationDays(), request.getChickSeparationDays(), "days");
        checkDiff(diffs, "Gender Identification", setting.getGenderIdentificationDays(), request.getGenderIdentificationDays(), "days");
        checkDiff(diffs, "Pairing to Egg Laying", setting.getPairingToEggLayingDays(), request.getPairingToEggLayingDays(), "days");
        checkDiff(diffs, "Natural Hatching Egg Threshold", setting.getNaturalHatchingEggThreshold(), request.getNaturalHatchingEggThreshold(), "eggs");
        checkDiff(diffs, "Brooder Period", setting.getBrooderDays(), request.getBrooderDays(), "days");
        checkDiff(diffs, "Chick Growth Period", setting.getChickGrowthDays(), request.getChickGrowthDays(), "days");
        checkDiff(diffs, "Adult Transition Age", setting.getAdultTransitionDays(), request.getAdultTransitionDays(), "days");
        checkDiff(diffs, "Minimum Pairing Age", setting.getMinimumPairingAgeDays(), request.getMinimumPairingAgeDays(), "days");
        checkDiff(diffs, "Starter Feed Allocation", setting.getFeedStarterGrams(), request.getFeedStarterGrams(), "g");
        checkDiff(diffs, "Grower Feed Allocation", setting.getFeedGrowerGrams(), request.getFeedGrowerGrams(), "g");
        checkDiff(diffs, "Layer Feed Allocation", setting.getFeedLayerGrams(), request.getFeedLayerGrams(), "g");
        checkDiff(diffs, "Breeder Feed Allocation", setting.getFeedBreederGrams(), request.getFeedBreederGrams(), "g");
        checkDiff(diffs, "Rooster Feed Allocation", setting.getFeedRoosterGrams(), request.getFeedRoosterGrams(), "g");

        String diffSummary = diffs.isEmpty() ? "No numerical values changed" : String.join(", ", diffs);

        log.info("AUDIT: User '{}' updated lifecycle rules for Farm ID {}: {}", username, farmId, diffSummary);

        setting.setEggIncubationDays(request.getEggIncubationDays());
        setting.setHatchingAutoCompletionDays(request.getHatchingAutoCompletionDays());
        setting.setChickSeparationDays(request.getChickSeparationDays());
        setting.setGenderIdentificationDays(request.getGenderIdentificationDays());
        setting.setPairingToEggLayingDays(request.getPairingToEggLayingDays());
        setting.setNaturalHatchingEggThreshold(request.getNaturalHatchingEggThreshold());
        setting.setBrooderDays(request.getBrooderDays());
        setting.setChickGrowthDays(request.getChickGrowthDays());
        setting.setAdultTransitionDays(request.getAdultTransitionDays());
        setting.setMinimumPairingAgeDays(request.getMinimumPairingAgeDays());
        setting.setFeedStarterGrams(request.getFeedStarterGrams());
        setting.setFeedGrowerGrams(request.getFeedGrowerGrams());
        setting.setFeedLayerGrams(request.getFeedLayerGrams());
        setting.setFeedBreederGrams(request.getFeedBreederGrams());
        setting.setFeedRoosterGrams(request.getFeedRoosterGrams());
        setting.setUpdatedAt(LocalDateTime.now());
        setting.setUpdatedBy(username);

        FarmLifecycleSetting saved = settingRepository.save(setting);

        // Recalculate affected future lifecycle events for active pairs and incubator batches
        if (request.getPairingToEggLayingDays() != null) {
            try {
                List<com.poultry.backend.entity.BreedingPair> activePairs = breedingPairRepository.findByStatusIn(List.of(
                        com.poultry.backend.entity.PairStatus.WAITING,
                        com.poultry.backend.entity.PairStatus.READY_FOR_EGG_LAYING,
                        com.poultry.backend.entity.PairStatus.ACTIVE
                ));
                for (com.poultry.backend.entity.BreedingPair pair : activePairs) {
                    Long pFarmId = pair.getFemaleChicken() != null ? pair.getFemaleChicken().getFarmId() : (pair.getMaleChicken() != null ? pair.getMaleChicken().getFarmId() : null);
                    if (farmId.equals(pFarmId) && pair.getEggLayingStartedAt() == null && pair.getStartDate() != null) {
                        pair.setExpectedEggLayingDate(pair.getStartDate().plusDays(request.getPairingToEggLayingDays()));
                        breedingPairRepository.save(pair);
                    }
                }
            } catch (Exception ex) {
                log.warn("Could not recalculate active breeding pairs on lifecycle rule update: {}", ex.getMessage());
            }
        }

        if (request.getEggIncubationDays() != null) {
            try {
                List<com.poultry.backend.entity.IncubatorBatch> activeBatches = incubatorBatchRepository.findByStatus(com.poultry.backend.entity.IncubatorStatus.ACTIVE);
                for (com.poultry.backend.entity.IncubatorBatch b : activeBatches) {
                    Long bFarmId = b.getSourceHen() != null ? b.getSourceHen().getFarmId() : (b.getBroodyHen() != null ? b.getBroodyHen().getFarmId() : null);
                    if (farmId.equals(bFarmId) && b.getStartDate() != null && b.getActualHatchDate() == null) {
                        b.setExpectedHatchDate(b.getStartDate().plusDays(request.getEggIncubationDays()));
                        incubatorBatchRepository.save(b);
                    }
                }
            } catch (Exception ex) {
                log.warn("Could not recalculate active incubator batches on lifecycle rule update: {}", ex.getMessage());
            }
        }

        // Invalidate and update cache immediately
        rulesCache.put(farmId, saved);

        // Record Audit Log entry
        String actorName = user != null ? user.getFullName() : username;
        String actorRole = isUserPrimaryOwner(farmId, user) ? "PRIMARY_OWNER" : "FARM_MANAGER";
        try {
            auditLogRepository.save(ConfigurationAuditLog.builder()
                    .farmId(farmId)
                    .actorId(user != null ? user.getId() : null)
                    .actorName(actorName)
                    .permissionUsed(isUserPrimaryOwner(farmId, user) ? "PRIMARY_OWNER" : "MANAGE_LIFECYCLE_SETTINGS")
                    .operationType("UPDATE")
                    .entityType("LIFECYCLE_SETTINGS")
                    .entityName("Farm Lifecycle & Feed Rules")
                    .category("LIFECYCLE")
                    .previousValue(null)
                    .newValue(diffSummary)
                    .details("Updated farm lifecycle rules and daily feed allocations")
                    .build());
        } catch (Exception ex) {
            log.warn("Could not record configuration audit log for lifecycle update: {}", ex.getMessage());
        }

        // Notify Primary Owner if changed by a manager
        if (!isUserPrimaryOwner(farmId, user)) {
            notifyOwnerOfLifecycleChange(farmId, actorName, diffSummary, saved.getId());
        }

        // Real-Time Event broadcast via SSE
        try {
            syncEventBroker.publishEvent(farmId, "LIFECYCLE_RULES_UPDATED", toResponse(saved, true));
        } catch (Exception ex) {
            log.warn("Could not publish sync event for lifecycle rules update: {}", ex.getMessage());
        }

        return toResponse(saved, true);
    }

    private void checkDiff(List<String> diffs, String label, Integer oldVal, Integer newVal, String unit) {
        if (!Objects.equals(oldVal, newVal) && oldVal != null && newVal != null) {
            diffs.add(label + " changed from " + oldVal + " " + unit + " to " + newVal + " " + unit);
        }
    }

    private void notifyOwnerOfLifecycleChange(Long farmId, String actorName, String diffSummary, Long settingId) {
        FarmMember ownerMember = farmMemberRepository.findByFarmId(farmId).stream()
                .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED)
                .findFirst()
                .orElse(null);

        if (ownerMember == null || ownerMember.getUser() == null) {
            return;
        }

        String title = "Lifecycle Setting Updated";
        String message = String.format("Farm Manager %s updated lifecycle settings: %s.", actorName, diffSummary);

        try {
            Notification notification = Notification.builder()
                    .title(title)
                    .message(message)
                    .notificationType(NotificationType.SYSTEM)
                    .sourceModule(SourceModule.SYSTEM)
                    .severity(Severity.INFO)
                    .recipientRole(RecipientRole.ADMIN)
                    .farmId(farmId)
                    .referenceType("LIFECYCLE_SETTINGS")
                    .referenceId(settingId)
                    .isRead(false)
                    .build();
            notificationRepository.save(notification);
        } catch (Exception ex) {
            log.warn("Could not persist in-app notification for owner: {}", ex.getMessage());
        }

        try {
            if (ownerMember.getUser().getEmail() != null) {
                emailService.sendEscalationEmail(
                        ownerMember.getUser().getEmail(),
                        "SmartPoultry: " + title,
                        message + "\n\nReview Lifecycle & Feed settings at: " + frontendUrl + "/settings.html#lifecycle"
                );
            }
        } catch (Exception ex) {
            log.warn("Could not dispatch email notification for lifecycle setting update: {}", ex.getMessage());
        }
    }

    @Override
    public int getEggIncubationDays(Long farmId) {
        return getEffectiveRules(farmId).getEggIncubationDays();
    }

    @Override
    public int getHatchingAutoCompletionDays(Long farmId) {
        return getEffectiveRules(farmId).getHatchingAutoCompletionDays();
    }

    @Override
    public int getChickSeparationDays(Long farmId) {
        return getEffectiveRules(farmId).getChickSeparationDays();
    }

    @Override
    public int getGenderIdentificationDays(Long farmId) {
        return getEffectiveRules(farmId).getGenderIdentificationDays();
    }

    @Override
    public int getPairingToEggLayingDays(Long farmId) {
        return getEffectiveRules(farmId).getPairingToEggLayingDays();
    }

    @Override
    public int getNaturalHatchingEggThreshold(Long farmId) {
        return getEffectiveRules(farmId).getNaturalHatchingEggThreshold();
    }

    @Override
    public int getBrooderDays(Long farmId) {
        return getEffectiveRules(farmId).getBrooderDays();
    }

    @Override
    public int getChickGrowthDays(Long farmId) {
        return getEffectiveRules(farmId).getChickGrowthDays();
    }

    @Override
    public int getAdultTransitionDays(Long farmId) {
        return getEffectiveRules(farmId).getAdultTransitionDays();
    }

    @Override
    public int getMinimumPairingAgeDays(Long farmId) {
        return getEffectiveRules(farmId).getMinimumPairingAgeDays();
    }

    @Override
    public int getFeedStarterGrams(Long farmId) {
        return getEffectiveRules(farmId).getFeedStarterGrams();
    }

    @Override
    public int getFeedGrowerGrams(Long farmId) {
        return getEffectiveRules(farmId).getFeedGrowerGrams();
    }

    @Override
    public int getFeedLayerGrams(Long farmId) {
        return getEffectiveRules(farmId).getFeedLayerGrams();
    }

    @Override
    public int getFeedBreederGrams(Long farmId) {
        return getEffectiveRules(farmId).getFeedBreederGrams();
    }

    @Override
    public int getFeedRoosterGrams(Long farmId) {
        return getEffectiveRules(farmId).getFeedRoosterGrams();
    }

    private LifecycleRulesDTOs.FarmLifecycleRulesResponse toResponse(FarmLifecycleSetting s, boolean isEditable) {
        return LifecycleRulesDTOs.FarmLifecycleRulesResponse.builder()
                .farmId(s.getFarmId())
                .eggIncubationDays(s.getEggIncubationDays())
                .hatchingAutoCompletionDays(s.getHatchingAutoCompletionDays())
                .chickSeparationDays(s.getChickSeparationDays())
                .genderIdentificationDays(s.getGenderIdentificationDays())
                .pairingToEggLayingDays(s.getPairingToEggLayingDays())
                .naturalHatchingEggThreshold(s.getNaturalHatchingEggThreshold())
                .brooderDays(s.getBrooderDays())
                .chickGrowthDays(s.getChickGrowthDays())
                .adultTransitionDays(s.getAdultTransitionDays())
                .minimumPairingAgeDays(s.getMinimumPairingAgeDays())
                .feedStarterGrams(s.getFeedStarterGrams())
                .feedGrowerGrams(s.getFeedGrowerGrams())
                .feedLayerGrams(s.getFeedLayerGrams())
                .feedBreederGrams(s.getFeedBreederGrams())
                .feedRoosterGrams(s.getFeedRoosterGrams())
                .updatedAt(s.getUpdatedAt())
                .updatedBy(s.getUpdatedBy())
                .isEditable(isEditable)
                .build();
    }
}
