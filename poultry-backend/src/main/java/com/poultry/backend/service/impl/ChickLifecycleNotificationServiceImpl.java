package com.poultry.backend.service.impl;

import com.poultry.backend.dto.ChickLifecycleNotificationDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.repository.ChickLifecycleNotificationRepository;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.repository.IncubatorBatchRepository;
import com.poultry.backend.service.ChickLifecycleNotificationService;
import com.poultry.backend.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChickLifecycleNotificationServiceImpl implements ChickLifecycleNotificationService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");
    private static final int FIVE_MINUTES_IN_SECONDS = 300;

    private final ChickLifecycleNotificationRepository notificationRepository;
    private final ChickenRepository chickenRepository;
    private final IncubatorBatchRepository incubatorBatchRepository;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;

    @Override
    @Transactional
    public void evaluateAllLifecycleNotifications() {
        log.info("Evaluating Chick Lifecycle Notifications (Day 25 Hatching, Day 35 Separation, Pending Gender)...");
        LocalDateTime now = LocalDateTime.now(IST_ZONE);
        LocalDate today = LocalDate.now(IST_ZONE);

        evaluateDay25HatchingCompletion(now, today);
        evaluateDay35SeparationEligibility(now, today);
        evaluatePendingGenderIdentification(now);
    }

    private void evaluateDay25HatchingCompletion(LocalDateTime now, LocalDate today) {
        List<IncubatorBatch> naturalBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getIncubationMethod() == IncubationMethod.NATURAL_BROODING || (b.getIncubationMethod() != null && b.getIncubationMethod().name().contains("NATURAL")))
                .filter(b -> b.getStartDate() != null)
                .collect(Collectors.toList());

        for (IncubatorBatch batch : naturalBatches) {
            long daysElapsed = ChronoUnit.DAYS.between(batch.getStartDate(), today) + 1;
            Long farmId = batch.getBroodyHen() != null ? batch.getBroodyHen().getFarmId() : (batch.getSourceHen() != null ? batch.getSourceHen().getFarmId() : null);
            int autoCompDays = farmLifecycleRulesService.getHatchingAutoCompletionDays(farmId);
            boolean isCompletedDay = daysElapsed >= autoCompDays || (batch.getActualHatchDate() != null && !batch.getActualHatchDate().isAfter(today));

            if (isCompletedDay) {
                Long henId = (batch.getBroodyHen() != null) ? batch.getBroodyHen().getId() : (batch.getSourceHen() != null ? batch.getSourceHen().getId() : null);
                Chicken hen = (henId != null) ? chickenRepository.findById(henId).orElse(null) : null;
                String henName = (hen != null && hen.getName() != null) ? hen.getName() : "Hen";
                String henCode = (hen != null) ? hen.getChickenCode() : ("CHK-" + henId);

                Optional<ChickLifecycleNotification> existing = notificationRepository
                        .findFirstByNotificationTypeAndHatchBatchIdAndStatusIn(
                                ChickLifecycleNotificationType.HATCHING_COMPLETED,
                                batch.getId(),
                                List.of(ChickLifecycleNotificationStatus.ACTIVE, ChickLifecycleNotificationStatus.DISMISSED)
                        );

                if (existing.isEmpty()) {
                    Long currentFarmId = SecurityUtils.getCurrentUserFarmId();
                    int recordedCount = (henId != null) ? chickenRepository.findByMotherId(henId).size() : 0;
                    ChickLifecycleNotification notification = ChickLifecycleNotification.builder()
                            .farmId(currentFarmId != null ? currentFarmId : 1L)
                            .notificationType(ChickLifecycleNotificationType.HATCHING_COMPLETED)
                            .status(ChickLifecycleNotificationStatus.ACTIVE)
                            .henId(henId)
                            .hatchBatchId(batch.getId())
                            .title("🐣 Hatching Period Completed")
                            .message(String.format("The %d-day natural hatching period has completed for Hen %s (%s). Chicks recorded: %d. Please review the hatching record.", autoCompDays, henName, henCode, recordedCount))
                            .createdAt(now)
                            .build();

                    notificationRepository.save(notification);
                    log.info("Created Day {} Hatching Completion notification for batch ID: {}", autoCompDays, batch.getId());
                }
            }
        }
    }

    private void evaluateDay35SeparationEligibility(LocalDateTime now, LocalDate today) {
        List<Chicken> allChicks = chickenRepository.findAll().stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .filter(c -> "WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()))
                .filter(c -> c.getDateOfBirth() != null)
                .collect(Collectors.toList());

        Map<Long, List<Chicken>> readyByMother = new HashMap<>();

        for (Chicken chick : allChicks) {
            long ageInDays = ChronoUnit.DAYS.between(chick.getDateOfBirth(), today);
            int sepDays = farmLifecycleRulesService.getChickSeparationDays(chick.getFarmId());
            if (ageInDays >= sepDays && chick.getMotherId() != null) {
                readyByMother.computeIfAbsent(chick.getMotherId(), k -> new ArrayList<>()).add(chick);
            }
        }

        // Active/Dismissed separation notifications check
        List<ChickLifecycleNotification> existingSepNotifs = notificationRepository
                .findByNotificationTypeAndStatusIn(
                        ChickLifecycleNotificationType.SEPARATION_AVAILABLE,
                        List.of(ChickLifecycleNotificationStatus.ACTIVE, ChickLifecycleNotificationStatus.DISMISSED)
                );

        for (ChickLifecycleNotification notif : existingSepNotifs) {
            Long motherId = notif.getHenId();
            List<Chicken> readyChicks = readyByMother.get(motherId);

            if (readyChicks == null || readyChicks.isEmpty()) {
                // All chicks separated! Permanently resolve notification
                notif.setStatus(ChickLifecycleNotificationStatus.RESOLVED);
                notif.setResolvedAt(now);
                notificationRepository.save(notif);
                log.info("Resolved Separation notification for mother ID: {} because all chicks are separated", motherId);
            } else {
                // Update message if chick count changed
                String henCode = "CHK-" + String.format("%06d", motherId);
                Chicken motherHen = chickenRepository.findById(motherId).orElse(null);
                if (motherHen != null) henCode = motherHen.getChickenCode();

                List<String> chickCodes = readyChicks.stream().map(Chicken::getChickenCode).collect(Collectors.toList());
                String newMsg = String.format("🐥 %d chicks under Hen %s are ready to be separated from the mother hen. Ready chicks: %s",
                        readyChicks.size(), henCode, String.join(", ", chickCodes));

                if (!newMsg.equals(notif.getMessage())) {
                    notif.setMessage(newMsg);
                    notificationRepository.save(notif);
                }
            }
        }

        // Create new notifications for mothers not yet notified
        for (Map.Entry<Long, List<Chicken>> entry : readyByMother.entrySet()) {
            Long motherId = entry.getKey();
            List<Chicken> readyChicks = entry.getValue();

            boolean exists = existingSepNotifs.stream().anyMatch(n -> Objects.equals(n.getHenId(), motherId));
            if (!exists) {
                Chicken motherHen = chickenRepository.findById(motherId).orElse(null);
                String henCode = motherHen != null ? motherHen.getChickenCode() : ("CHK-" + motherId);
                List<String> chickCodes = readyChicks.stream().map(Chicken::getChickenCode).collect(Collectors.toList());

                Long currentFarmId = SecurityUtils.getCurrentUserFarmId();
                ChickLifecycleNotification notification = ChickLifecycleNotification.builder()
                        .farmId(currentFarmId != null ? currentFarmId : 1L)
                        .notificationType(ChickLifecycleNotificationType.SEPARATION_AVAILABLE)
                        .status(ChickLifecycleNotificationStatus.ACTIVE)
                        .henId(motherId)
                        .title("🐥 Chick Separation Available")
                        .message(String.format("🐥 %d chicks under Hen %s are ready to be separated from the mother hen. Ready chicks: %s",
                                readyChicks.size(), henCode, String.join(", ", chickCodes)))
                        .createdAt(now)
                        .build();

                notificationRepository.save(notification);
                log.info("Created Day 35 Separation Available notification for Hen ID: {}", motherId);
            }
        }
    }

    private void evaluatePendingGenderIdentification(LocalDateTime now) {
        List<Chicken> pendingChicks = chickenRepository.findAll().stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .filter(c -> "SEPARATED".equalsIgnoreCase(c.getChickStatus()) || "WITH_FOSTER_HEN".equalsIgnoreCase(c.getChickStatus()))
                .filter(c -> "PENDING".equalsIgnoreCase(c.getGenderStatus()) || c.getGender() == Gender.UNKNOWN)
                .collect(Collectors.toList());

        List<ChickLifecycleNotification> existingGenderNotifs = notificationRepository
                .findByNotificationTypeAndStatusIn(
                        ChickLifecycleNotificationType.GENDER_IDENTIFICATION_PENDING,
                        List.of(ChickLifecycleNotificationStatus.ACTIVE, ChickLifecycleNotificationStatus.DISMISSED)
                );

        if (pendingChicks.isEmpty()) {
            for (ChickLifecycleNotification notif : existingGenderNotifs) {
                notif.setStatus(ChickLifecycleNotificationStatus.RESOLVED);
                notif.setResolvedAt(now);
                notificationRepository.save(notif);
            }
        } else {
            if (existingGenderNotifs.isEmpty()) {
                ChickLifecycleNotification notification = ChickLifecycleNotification.builder()
                        .farmId(1L)
                        .notificationType(ChickLifecycleNotificationType.GENDER_IDENTIFICATION_PENDING)
                        .status(ChickLifecycleNotificationStatus.ACTIVE)
                        .title("⚠️ Gender Identification Pending")
                        .message(String.format("⚠️ %d separated chicks require gender identification.", pendingChicks.size()))
                        .createdAt(now)
                        .build();

                notificationRepository.save(notification);
                log.info("Created Pending Gender Identification notification for {} chicks", pendingChicks.size());
            } else {
                for (ChickLifecycleNotification notif : existingGenderNotifs) {
                    String newMsg = String.format("⚠️ %d separated chicks require gender identification.", pendingChicks.size());
                    if (!newMsg.equals(notif.getMessage())) {
                        notif.setMessage(newMsg);
                        notificationRepository.save(notif);
                    }
                }
            }
        }
    }

    @Override
    @Transactional
    public List<ChickLifecycleNotificationDTOs.ChickNotificationResponse> getActiveNotificationsForCurrentFarm() {
        evaluateAllLifecycleNotifications();

        Long farmId = SecurityUtils.getCurrentUserFarmId();
        LocalDateTime now = LocalDateTime.now(IST_ZONE);

        List<ChickLifecycleNotification> notifs = notificationRepository.findByFarmIdAndStatusIn(
                farmId, List.of(ChickLifecycleNotificationStatus.ACTIVE, ChickLifecycleNotificationStatus.DISMISSED)
        );

        List<ChickLifecycleNotificationDTOs.ChickNotificationResponse> result = new ArrayList<>();

        for (ChickLifecycleNotification notif : notifs) {
            // Check 5-minute dismissal timeout
            if (notif.getStatus() == ChickLifecycleNotificationStatus.DISMISSED) {
                if (notif.getDismissedAt() != null) {
                    long elapsedSeconds = ChronoUnit.SECONDS.between(notif.getDismissedAt(), now);
                    if (elapsedSeconds >= FIVE_MINUTES_IN_SECONDS) {
                        // Re-enable after 5 minutes!
                        notif.setStatus(ChickLifecycleNotificationStatus.ACTIVE);
                        notif.setDismissedAt(null);
                        notificationRepository.save(notif);
                    } else {
                        // Still inside 5-minute dismissal window
                        continue;
                    }
                }
            }

            result.add(mapToDto(notif));
        }

        return result;
    }

    @Override
    @Transactional
    public ChickLifecycleNotificationDTOs.ChickNotificationResponse dismissNotification(Long id) {
        ChickLifecycleNotification notif = notificationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Chick notification not found with ID: " + id));

        notif.setStatus(ChickLifecycleNotificationStatus.DISMISSED);
        notif.setDismissedAt(LocalDateTime.now(IST_ZONE));
        ChickLifecycleNotification saved = notificationRepository.save(notif);

        log.info("Worker dismissed chick lifecycle notification ID: {} for 5 minutes", id);
        return mapToDto(saved);
    }

    @Override
    @Transactional
    public ChickLifecycleNotificationDTOs.ChickNotificationResponse resolveNotification(Long id) {
        ChickLifecycleNotification notif = notificationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Chick notification not found with ID: " + id));

        notif.setStatus(ChickLifecycleNotificationStatus.RESOLVED);
        notif.setResolvedAt(LocalDateTime.now(IST_ZONE));
        ChickLifecycleNotification saved = notificationRepository.save(notif);

        log.info("Resolved chick lifecycle notification ID: {}", id);
        return mapToDto(saved);
    }

    private ChickLifecycleNotificationDTOs.ChickNotificationResponse mapToDto(ChickLifecycleNotification notif) {
        String henCode = null;
        String henName = null;

        if (notif.getHenId() != null) {
            Chicken hen = chickenRepository.findById(notif.getHenId()).orElse(null);
            if (hen != null) {
                henCode = hen.getChickenCode();
                henName = hen.getName();
            } else {
                henCode = "CHK-" + String.format("%06d", notif.getHenId());
            }
        }

        String chickCode = null;
        if (notif.getChickId() != null) {
            Chicken chick = chickenRepository.findById(notif.getChickId()).orElse(null);
            if (chick != null) {
                chickCode = chick.getChickenCode();
            }
        }

        return ChickLifecycleNotificationDTOs.ChickNotificationResponse.builder()
                .id(notif.getId())
                .farmId(notif.getFarmId())
                .notificationType(notif.getNotificationType())
                .status(notif.getStatus())
                .henId(notif.getHenId())
                .henCode(henCode)
                .henName(henName)
                .chickId(notif.getChickId())
                .chickCode(chickCode)
                .hatchBatchId(notif.getHatchBatchId())
                .title(notif.getTitle())
                .message(notif.getMessage())
                .createdAt(notif.getCreatedAt())
                .dismissedAt(notif.getDismissedAt())
                .resolvedAt(notif.getResolvedAt())
                .build();
    }
}
