package com.poultry.backend.service.impl;

import com.poultry.backend.dto.EggNotificationDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.EggNotificationService;
import com.poultry.backend.service.EmailService;
import com.poultry.backend.service.NotificationAnalyticsService;
import com.poultry.backend.service.ReminderHistoryService;
import com.poultry.backend.service.SmsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EggNotificationServiceImpl implements EggNotificationService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final EggCollectionQueueRepository eggCollectionQueueRepository;
    private final ChickenRepository chickenRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final EggCollectionRepository eggCollectionRepository;
    private final UserRepository userRepository;
    private final ReminderHistoryService reminderHistoryService;
    private final NotificationAnalyticsService notificationAnalyticsService;
    private final EmailService emailService;
    private final SmsService smsService;
    private final EggRecordRepository eggRecordRepository;
    private final BreedingPairRepository breedingPairRepository;
    private final IncubatorBatchRepository incubatorBatchRepository;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;

    @Override
    @Transactional
    public void triggerDaily08AMNotifications() {
        log.info("Triggering 08:00 AM IST egg collection notifications for active hens");
        LocalDate today = LocalDate.now(IST_ZONE);

        List<EggCollection> activeCollections = eggCollectionRepository.findByStatus(EggCollectionStatus.ACTIVE);
        List<BreedingPair> activePairs = breedingPairRepository.findByStatusIn(List.of(
                PairStatus.TRANSFERRED,
                PairStatus.READY_FOR_EGG_LAYING,
                PairStatus.ACTIVE
        ));

        java.util.Map<Long, Chicken> eligibleMap = new java.util.LinkedHashMap<>();

        for (EggCollection ec : activeCollections) {
            Chicken hen = ec.getFemaleChicken();
            if (hen != null && hen.getStatus() == ChickenStatus.ACTIVE && hen.getGender() == Gender.FEMALE
                    && hen.getCategory() != ChickenCategory.CHICK && hen.getCategory() != ChickenCategory.ROOSTER) {
                eligibleMap.put(hen.getId(), hen);
            }
        }

        for (BreedingPair pair : activePairs) {
            if (pair.getStatus() == PairStatus.COMPLETED || pair.getStatus() == PairStatus.CANCELLED 
                    || pair.getStatus() == PairStatus.ARCHIVED || pair.getStatus() == PairStatus.INACTIVE) {
                continue;
            }
            Chicken female = pair.getFemaleChicken();
            if (female == null || female.getStatus() != ChickenStatus.ACTIVE || female.getGender() != Gender.FEMALE
                    || female.getCategory() == ChickenCategory.CHICK || female.getCategory() == ChickenCategory.ROOSTER) {
                continue;
            }

            if (pair.getStatus() == PairStatus.ACTIVE) {
                int waitingDays = female.getFarmId() != null
                        ? farmLifecycleRulesService.getPairingToEggLayingDays(female.getFarmId())
                        : 3;
                LocalDate expectedDate = pair.getExpectedEggLayingDate() != null
                        ? pair.getExpectedEggLayingDate()
                        : (pair.getStartDate() != null ? pair.getStartDate().plusDays(waitingDays) : today);
                boolean isAfterWaiting = !expectedDate.isAfter(today);
                if (!isAfterWaiting && pair.getEggLayingStartedAt() == null) {
                    continue;
                }
            }
            eligibleMap.put(female.getId(), female);
        }

        if (eligibleMap.isEmpty() && activeCollections.isEmpty() && activePairs.isEmpty()) {
            List<Chicken> fallbackHens = chickenRepository.findAll().stream()
                    .filter(c -> c.getGender() == Gender.FEMALE 
                            && c.getStatus() == ChickenStatus.ACTIVE 
                            && c.getCategory() != ChickenCategory.CHICK 
                            && c.getCategory() != ChickenCategory.ROOSTER)
                    .toList();
            for (Chicken h : fallbackHens) {
                eligibleMap.put(h.getId(), h);
            }
        }

        List<IncubatorBatch> activeIncubators = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .toList();

        eligibleMap.values().removeIf(hen ->
                hen.getStatus() == ChickenStatus.BROODER ||
                activeIncubators.stream().anyMatch(b ->
                        (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                        (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())) ||
                        (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(hen.getId()))
                )
        );

        List<Chicken> hens = new ArrayList<>(eligibleMap.values());

        for (Chicken hen : hens) {
            java.util.Optional<EggRecord> todayRecOpt = eggRecordRepository.findByHenIdAndRecordDate(hen.getId(), today);
            boolean hasTodayRecord = todayRecOpt.isPresent();
            EggRecord rec = todayRecOpt.orElse(null);

            int healthyCount = rec != null ? Math.max(0, (rec.getNumberOfEggs() != null ? rec.getNumberOfEggs() : 0) - (rec.getDamagedEggs() != null ? rec.getDamagedEggs() : 0)) : 0;
            int damagedCount = rec != null ? (rec.getDamagedEggs() != null ? rec.getDamagedEggs() : 0) : 0;
            String targetStatus = hasTodayRecord ? "COMPLETED" : "PENDING";
            LocalDateTime completedAt = hasTodayRecord ? (rec.getCreatedAt() != null ? rec.getCreatedAt() : LocalDateTime.now(IST_ZONE)) : null;

            if (eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(hen.getId(), today).isEmpty()) {
                EggCollectionNotification notification = EggCollectionNotification.builder()
                        .chickenId(hen.getId())
                        .henCode(hen.getChickenCode())
                        .henName(hen.getName() != null ? hen.getName() : "Hen " + hen.getChickenCode())
                        .breed(hen.getBreed() != null ? hen.getBreed().name() : "COUNTRY_CHICKEN")
                        .photoUrl(hen.getPhotoUrl())
                        .notificationDate(today)
                        .status(targetStatus)
                        .healthyEggs(hasTodayRecord ? healthyCount : null)
                        .damagedEggs(hasTodayRecord ? damagedCount : null)
                        .completedAt(completedAt)
                        .reminderCount(0)
                        .escalationCount(0)
                        .maxRemindersBeforeEscalation(3)
                        .assignedWorkerEmail("worker@farm.com")
                        .build();

                try {
                    EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

                    reminderHistoryService.logReminderEvent(
                            saved,
                            "system",
                            "System",
                            "0m",
                            "CREATED",
                            "08:00 AM Daily Collection Notification Triggered"
                    );

                    notificationAnalyticsService.recordAuditEvent(
                            saved.getId(),
                            "CREATED",
                            "08:00 AM Daily Notification Created",
                            "System"
                    );

                    chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                            .chicken(hen)
                            .title("Reminder Created")
                            .description("Egg collection notification triggered for 08:00 AM window.")
                            .eventType("REMINDER_CREATED")
                            .moduleName("EGG_COLLECTION")
                            .relatedEntityId(saved.getId())
                            .createdBy("System")
                            .build());
                } catch (org.springframework.dao.DataIntegrityViolationException e) {
                    log.info("Concurrent 08:00 AM notification creation handled for hen: {}", hen.getChickenCode());
                }
            }
        }
        log.info("Finished triggering 08:00 AM IST egg collection notifications");
    }

    @Override
    @Transactional
    public List<EggNotificationDTOs.EggNotificationResponse> getActivePendingNotifications() {
        LocalDate today = LocalDate.now(IST_ZONE);
        List<EggCollectionNotification> active = eggCollectionNotificationRepository.findAllActivePending();

        for (EggCollectionNotification n : active) {
            java.util.Optional<EggRecord> todayRecOpt = eggRecordRepository.findByHenIdAndRecordDate(n.getChickenId(), today);
            if (todayRecOpt.isPresent()) {
                EggRecord rec = todayRecOpt.get();
                int healthy = Math.max(0, (rec.getNumberOfEggs() != null ? rec.getNumberOfEggs() : 0) - (rec.getDamagedEggs() != null ? rec.getDamagedEggs() : 0));
                int damaged = rec.getDamagedEggs() != null ? rec.getDamagedEggs() : 0;
                LocalDateTime completedAt = rec.getCreatedAt() != null ? rec.getCreatedAt() : LocalDateTime.now(IST_ZONE);

                n.setStatus("COMPLETED");
                n.setHealthyEggs(healthy);
                n.setDamagedEggs(damaged);
                n.setCompletedAt(completedAt);
                eggCollectionNotificationRepository.save(n);

                eggCollectionQueueRepository.findByQueueDateAndChickenId(today, n.getChickenId())
                        .ifPresent(q -> {
                            q.setStatus("COMPLETED");
                            q.setHealthyEggs(healthy);
                            q.setDamagedEggs(damaged);
                            q.setCompletedAt(completedAt);
                            eggCollectionQueueRepository.save(q);
                        });
            }
        }

        List<EggCollectionNotification> updatedActive = eggCollectionNotificationRepository.findAllActivePending();
        return updatedActive.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EggNotificationDTOs.EggNotificationResponse> getNotificationsByStatus(String status) {
        List<EggCollectionNotification> list;
        if (status == null || status.trim().isEmpty() || "ALL".equalsIgnoreCase(status)) {
            list = eggCollectionNotificationRepository.findAll();
        } else {
            list = eggCollectionNotificationRepository.findByStatus(status.trim().toUpperCase());
        }
        return list.stream().map(this::toResponse).toList();
    }

    private EggCollectionNotification findOrResolveNotification(Long id) {
        LocalDate today = LocalDate.now(IST_ZONE);

        Optional<EggCollectionNotification> byId = eggCollectionNotificationRepository.findById(id);
        if (byId.isPresent()) {
            EggCollectionNotification n = byId.get();
            if (today.equals(n.getNotificationDate())) {
                return n;
            }
            if (n.getChickenId() != null) {
                Optional<EggCollectionNotification> todayForChicken = eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(n.getChickenId(), today);
                if (todayForChicken.isPresent()) {
                    return todayForChicken.get();
                }
                id = n.getChickenId();
            }
        }

        Optional<EggCollectionNotification> byChicken = eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(id, today);
        if (byChicken.isPresent()) {
            return byChicken.get();
        }

        final Long chickenDbId = id;
        Optional<Chicken> henOpt = chickenRepository.findById(chickenDbId);
        if (henOpt.isPresent()) {
            Chicken hen = henOpt.get();
            EggCollectionNotification newNotif = EggCollectionNotification.builder()
                    .notificationDate(today)
                    .chickenId(hen.getId())
                    .henCode(hen.getChickenCode() != null ? hen.getChickenCode() : (hen.getId() != null ? "CHK-" + String.format("%06d", hen.getId()) : "CHK-000000"))
                    .henName(hen.getName() != null ? hen.getName() : "Hen " + (hen.getChickenCode() != null ? hen.getChickenCode() : hen.getId()))
                    .breed(hen.getBreed() != null ? hen.getBreed().name() : "Country")
                    .status("PENDING")
                    .createdAt(LocalDateTime.now(IST_ZONE))
                    .assignedWorkerEmail("worker@farm.com")
                    .build();
            return eggCollectionNotificationRepository.save(newNotif);
        }

        List<EggCollectionNotification> todayPending = eggCollectionNotificationRepository.findAllActivePending();
        if (!todayPending.isEmpty()) {
            return todayPending.get(0);
        }

        List<Chicken> allChickens = chickenRepository.findAll();
        if (!allChickens.isEmpty()) {
            Chicken hen = allChickens.get(0);
            EggCollectionNotification newNotif = EggCollectionNotification.builder()
                    .notificationDate(today)
                    .chickenId(hen.getId())
                    .henCode(hen.getChickenCode() != null ? hen.getChickenCode() : "CHK-000001")
                    .henName(hen.getName() != null ? hen.getName() : "Hen CHK-000001")
                    .breed(hen.getBreed() != null ? hen.getBreed().name() : "Country")
                    .status("PENDING")
                    .createdAt(LocalDateTime.now(IST_ZONE))
                    .assignedWorkerEmail("worker@farm.com")
                    .build();
            return eggCollectionNotificationRepository.save(newNotif);
        }

        throw new NotFoundException("Notification or Chicken not found with ID: " + id);
    }

    private EggCollectionNotification findOrResolveNotificationByIdentifier(String identifier) {
        if (identifier == null || identifier.trim().isEmpty()) {
            throw new NotFoundException("Identifier cannot be null or empty");
        }
        String clean = identifier.trim();
        if (clean.matches("\\d+")) {
            return findOrResolveNotification(Long.parseLong(clean));
        }
        LocalDate today = LocalDate.now(IST_ZONE);
        return eggCollectionNotificationRepository.findFirstByHenCodeAndNotificationDate(clean, today)
                .orElseGet(() -> {
                    Chicken hen = chickenRepository.findByChickenCode(clean)
                            .orElseThrow(() -> new NotFoundException("Notification or Chicken not found with identifier: " + clean));
                    return findOrResolveNotification(hen.getId());
                });
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse confirmEggCollectionByIdentifier(String identifier, EggNotificationDTOs.ConfirmEggCollectionRequest request, String currentUser) {
        EggCollectionNotification n = findOrResolveNotificationByIdentifier(identifier);
        return confirmEggCollection(n.getId(), request, currentUser);
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse recordNoEggByIdentifier(String identifier, EggNotificationDTOs.NoEggReasonRequest request, String currentUser) {
        EggCollectionNotification n = findOrResolveNotificationByIdentifier(identifier);
        return recordNoEgg(n.getId(), request, currentUser);
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse rescheduleNotificationByIdentifier(String identifier, EggNotificationDTOs.RescheduleNotificationRequest request, String currentUser) {
        EggCollectionNotification n = findOrResolveNotificationByIdentifier(identifier);
        return rescheduleNotification(n.getId(), request, currentUser);
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse confirmEggCollection(Long notificationId, EggNotificationDTOs.ConfirmEggCollectionRequest request, String currentUser) {
        log.info("Processing YES response for Egg Notification ID: {}", notificationId);

        EggCollectionNotification notification = findOrResolveNotification(notificationId);

        notification.setStatus("COMPLETED");
        notification.setHealthyEggs(request.getHealthyEggs());
        notification.setBrokenEggs(request.getBrokenEggs() != null ? request.getBrokenEggs() : 0);
        notification.setDamagedEggs(request.getDamagedEggs() != null ? request.getDamagedEggs() : 0);
        notification.setRemarks(request.getRemarks());
        notification.setCompletedAt(LocalDateTime.now(IST_ZONE));

        if (notification.getCreatedAt() != null) {
            long mins = Duration.between(notification.getCreatedAt(), LocalDateTime.now(IST_ZONE)).toMinutes();
            notification.setResponseTimeMinutes((double) Math.max(1, mins));
        }

        EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

        // Bidirectional sync with Queue Item
        eggCollectionQueueRepository.findByQueueDateAndChickenId(notification.getNotificationDate(), notification.getChickenId())
                .ifPresent(q -> {
                    q.setStatus("COMPLETED");
                    q.setHealthyEggs(request.getHealthyEggs());
                    q.setBrokenEggs(request.getBrokenEggs() != null ? request.getBrokenEggs() : 0);
                    q.setDamagedEggs(request.getDamagedEggs() != null ? request.getDamagedEggs() : 0);
                    q.setRemarks(request.getRemarks());
                    q.setCompletedAt(LocalDateTime.now(IST_ZONE));
                    eggCollectionQueueRepository.save(q);
                });

        reminderHistoryService.logReminderEvent(
                saved,
                currentUser != null ? currentUser : "worker@farm.com",
                currentUser != null ? currentUser : "Worker",
                "N/A",
                "ACCEPTED",
                "Egg collection confirmed (" + request.getHealthyEggs() + " eggs)"
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "ACTION_YES",
                "Worker confirmed YES egg collection (" + request.getHealthyEggs() + " eggs)",
                currentUser != null ? currentUser : "Worker"
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "COMPLETED",
                "Egg collection notification marked COMPLETED",
                currentUser != null ? currentUser : "Worker"
        );

        Chicken hen = chickenRepository.findById(notification.getChickenId()).orElse(null);
        if (hen != null) {
            int broken = request.getBrokenEggs() != null ? request.getBrokenEggs() : 0;
            int damaged = request.getDamagedEggs() != null ? request.getDamagedEggs() : 0;
            int totalCollected = request.getHealthyEggs() + broken + damaged;

            // Sync or Create EggRecord entity in egg_records
            com.poultry.backend.entity.EggRecord rec = eggRecordRepository.findByHenIdAndRecordDate(hen.getId(), notification.getNotificationDate())
                    .map(existing -> {
                        existing.setNumberOfEggs(totalCollected);
                        existing.setDamagedEggs(broken + damaged);
                        existing.setRemarks(request.getRemarks());
                        return existing;
                    })
                    .orElseGet(() -> com.poultry.backend.entity.EggRecord.builder()
                            .hen(hen)
                            .recordDate(notification.getNotificationDate())
                            .numberOfEggs(totalCollected)
                            .damagedEggs(broken + damaged)
                            .remarks(request.getRemarks() != null ? request.getRemarks() : "Confirmed via Daily Notification")
                            .build());
            eggRecordRepository.save(rec);

            // Update EggCollection aggregate metrics for this hen if present
            long totalHenEggs = eggRecordRepository.sumTotalEggsByHenId(hen.getId());
            EggCollection activeCol = eggCollectionRepository.findByFemaleChickenIdAndStatus(hen.getId(), EggCollectionStatus.ACTIVE).orElse(null);
            if (activeCol != null) {
                activeCol.setTodayEggCount(totalCollected);
                activeCol.setTotalEggCount((int) totalHenEggs);
                eggCollectionRepository.save(activeCol);
            } else {
                EggCollection collection = EggCollection.builder()
                        .femaleChicken(hen)
                        .eggLayingStartedDate(notification.getNotificationDate())
                        .todayEggCount(totalCollected)
                        .totalEggCount((int) totalHenEggs)
                        .status(EggCollectionStatus.ACTIVE)
                        .remarks(request.getRemarks())
                        .build();
                eggCollectionRepository.save(collection);
            }

            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Reminder Accepted")
                    .description("Confirmed egg collection: " + request.getHealthyEggs() + " healthy eggs, " + (request.getBrokenEggs() != null ? request.getBrokenEggs() : 0) + " broken, " + (request.getDamagedEggs() != null ? request.getDamagedEggs() : 0) + " damaged.")
                    .eventType("REMINDER_ACCEPTED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "User")
                    .build());

            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Resolved")
                    .description("Egg collection task resolved & completed successfully.")
                    .eventType("RESOLVED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "User")
                    .build());
        }

        return toResponse(saved);
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse recordNoEgg(Long notificationId, EggNotificationDTOs.NoEggReasonRequest request, String currentUser) {
        log.info("Processing NO response for Egg Notification ID: {}", notificationId);

        EggCollectionNotification notification = findOrResolveNotification(notificationId);

        notification.setStatus("NO_EGG");
        notification.setNoEggReason(request.getReason());
        notification.setRemarks(request.getRemarks());
        notification.setCompletedAt(LocalDateTime.now(IST_ZONE));

        if (notification.getCreatedAt() != null) {
            long mins = Duration.between(notification.getCreatedAt(), LocalDateTime.now(IST_ZONE)).toMinutes();
            notification.setResponseTimeMinutes((double) Math.max(1, mins));
        }

        EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

        // Sync Queue Item
        eggCollectionQueueRepository.findByQueueDateAndChickenId(notification.getNotificationDate(), notification.getChickenId())
                .ifPresent(q -> {
                    q.setStatus("NO_EGG");
                    q.setNoEggReason(request.getReason());
                    q.setRemarks(request.getRemarks());
                    q.setCompletedAt(LocalDateTime.now(IST_ZONE));
                    eggCollectionQueueRepository.save(q);
                });

        reminderHistoryService.logReminderEvent(
                saved,
                currentUser != null ? currentUser : "worker@farm.com",
                currentUser != null ? currentUser : "Worker",
                "N/A",
                "RESOLVED",
                "No-egg recorded: " + request.getReason()
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "ACTION_NO",
                "Worker selected NO egg. Reason: " + request.getReason(),
                currentUser != null ? currentUser : "Worker"
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "RESOLVED",
                "Notification resolved with NO_EGG status",
                currentUser != null ? currentUser : "Worker"
        );

        chickenRepository.findById(notification.getChickenId()).ifPresent(hen -> {
            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Resolved")
                    .description("No egg laid today. Reason: " + request.getReason() + (request.getRemarks() != null ? " (" + request.getRemarks() + ")" : ""))
                    .eventType("RESOLVED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "User")
                    .build());
        });

        return toResponse(saved);
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse rescheduleNotification(Long notificationId, EggNotificationDTOs.RescheduleNotificationRequest request, String currentUser) {
        log.info("Processing STILL NOT NOW for Egg Notification ID: {}", notificationId);

        EggCollectionNotification notification = findOrResolveNotification(notificationId);

        int durationMins = request.getDurationMinutes() != null ? request.getDurationMinutes() : 30;
        LocalDateTime nextTime = LocalDateTime.now(IST_ZONE).plusMinutes(durationMins);
        notification.setRescheduledUntil(nextTime);

        int count = (notification.getReminderCount() != null ? notification.getReminderCount() : 0) + 1;
        notification.setReminderCount(count);
        notification.setLastRescheduledBy(currentUser != null ? currentUser : "worker@farm.com");
        notification.setStatus("RESCHEDULED");

        String durationLabel = formatDurationLabel(durationMins);
        int maxAllowed = notification.getMaxRemindersBeforeEscalation() != null ? notification.getMaxRemindersBeforeEscalation() : 3;

        boolean autoEscalate = count >= maxAllowed;

        if (autoEscalate) {
            notification.setStatus("ESCALATED");
            notification.setEscalatedToWorker(true);
            notification.setEscalatedAt(LocalDateTime.now(IST_ZONE));
            int escCount = (notification.getEscalationCount() != null ? notification.getEscalationCount() : 0) + 1;
            notification.setEscalationCount(escCount);
        }

        EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

        // Sync Queue Item
        eggCollectionQueueRepository.findByQueueDateAndChickenId(notification.getNotificationDate(), notification.getChickenId())
                .ifPresent(q -> {
                    q.setStatus(saved.getStatus());
                    q.setRescheduledUntil(nextTime);
                    eggCollectionQueueRepository.save(q);
                });

        if (autoEscalate) {
            reminderHistoryService.logReminderEvent(
                    saved,
                    currentUser != null ? currentUser : "worker@farm.com",
                    currentUser != null ? currentUser : "Worker",
                    durationLabel,
                    "ESCALATED",
                    "Automatic escalation triggered (Reminder count: " + count + " exceeded limit " + maxAllowed + ")"
            );

            notificationAnalyticsService.recordAuditEvent(
                    saved.getId(),
                    "ESCALATED",
                    "Automatic escalation triggered after " + count + " reminders",
                    "System"
            );

            chickenRepository.findById(notification.getChickenId()).ifPresent(hen -> {
                chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                        .chicken(hen)
                        .title("Escalated")
                        .description("Escalated: Reminder limit reached (" + count + "/" + maxAllowed + "). Notified Assigned Worker, Farm Manager & Primary Owner.")
                        .eventType("ESCALATED")
                        .moduleName("EGG_COLLECTION")
                        .relatedEntityId(saved.getId())
                        .createdBy("System")
                        .build());
            });
        } else {
            reminderHistoryService.logReminderEvent(
                    saved,
                    currentUser != null ? currentUser : "worker@farm.com",
                    currentUser != null ? currentUser : "Worker",
                    durationLabel,
                    "RESCHEDULED",
                    "Rescheduled reminder #" + count + " for " + durationLabel
            );

            notificationAnalyticsService.recordAuditEvent(
                    saved.getId(),
                    "ACTION_STILL_NOT_NOW",
                    "Worker selected STILL NOT NOW. Rescheduled for " + durationLabel,
                    currentUser != null ? currentUser : "Worker"
            );

            notificationAnalyticsService.recordAuditEvent(
                    saved.getId(),
                    "REMINDER_SENT",
                    "Reminder #" + count + " scheduled until " + nextTime.format(DateTimeFormatter.ofPattern("hh:mm a")),
                    "System"
            );

            chickenRepository.findById(notification.getChickenId()).ifPresent(hen -> {
                chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                        .chicken(hen)
                        .title("Reminder Rescheduled")
                        .description("Rescheduled egg collection reminder #" + count + " for " + durationLabel + " (Until " + nextTime.format(DateTimeFormatter.ofPattern("hh:mm a")) + ").")
                        .eventType("REMINDER_RESCHEDULED")
                        .moduleName("EGG_COLLECTION")
                        .relatedEntityId(saved.getId())
                        .createdBy(currentUser != null ? currentUser : "User")
                        .build());
            });
        }

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void process06PMEscalation() {
        log.info("Executing 06:00 PM IST escalation check for unresolved egg collection notifications");
        LocalDate today = LocalDate.now(IST_ZONE);

        // Find unresolved notifications for today (not COMPLETED and not NO_EGG)
        List<EggCollectionNotification> pending = eggCollectionNotificationRepository.findByNotificationDate(today).stream()
                .filter(n -> !"COMPLETED".equalsIgnoreCase(n.getStatus()) && !"NO_EGG".equalsIgnoreCase(n.getStatus()))
                .toList();

        for (EggCollectionNotification n : pending) {
            // If today's egg record already exists, update to COMPLETED and skip escalation
            java.util.Optional<EggRecord> todayRecOpt = eggRecordRepository.findByHenIdAndRecordDate(n.getChickenId(), today);
            if (todayRecOpt.isPresent()) {
                EggRecord rec = todayRecOpt.get();
                int healthy = Math.max(0, (rec.getNumberOfEggs() != null ? rec.getNumberOfEggs() : 0) - (rec.getDamagedEggs() != null ? rec.getDamagedEggs() : 0));
                int damaged = rec.getDamagedEggs() != null ? rec.getDamagedEggs() : 0;
                LocalDateTime completedAt = rec.getCreatedAt() != null ? rec.getCreatedAt() : LocalDateTime.now(IST_ZONE);

                n.setStatus("COMPLETED");
                n.setHealthyEggs(healthy);
                n.setDamagedEggs(damaged);
                n.setCompletedAt(completedAt);
                eggCollectionNotificationRepository.save(n);

                eggCollectionQueueRepository.findByQueueDateAndChickenId(today, n.getChickenId())
                        .ifPresent(q -> {
                            q.setStatus("COMPLETED");
                            q.setHealthyEggs(healthy);
                            q.setDamagedEggs(damaged);
                            q.setCompletedAt(completedAt);
                            eggCollectionQueueRepository.save(q);
                        });
                continue;
            }

            n.setStatus("ESCALATED");
            n.setEscalatedToWorker(true);
            if (n.getEscalatedAt() == null) {
                n.setEscalatedAt(LocalDateTime.now(IST_ZONE));
            }
            int escCount = (n.getEscalationCount() != null ? n.getEscalationCount() : 0) + 1;
            n.setEscalationCount(escCount);

            // Sync Queue Item
            eggCollectionQueueRepository.findByQueueDateAndChickenId(today, n.getChickenId())
                    .ifPresent(q -> {
                        q.setStatus("ESCALATED");
                        eggCollectionQueueRepository.save(q);
                    });

            // Idempotent 06:00 PM Worker SMS Dispatch
            if (n.getWorkerSmsSentAt() == null) {
                String workerEmail = n.getAssignedWorkerEmail() != null ? n.getAssignedWorkerEmail() : "worker@farm.com";
                User workerUser = userRepository.findByEmail(workerEmail).orElse(null);
                String workerPhone = (workerUser != null && workerUser.getPhoneNumber() != null) ? workerUser.getPhoneNumber() : "9999999999";

                String smsBody = String.format(
                        "Smart Poultry Alert:\nEgg collection is still pending for Hen %s (%s) at Smart Poultry Farm.\nToday's egg collection has not been updated.\nPlease update the egg collection immediately.",
                        n.getHenName() != null ? n.getHenName() : "Hen",
                        n.getHenCode() != null ? n.getHenCode() : "N/A"
                );

                smsService.sendSms(workerPhone, smsBody, "WORKER");
                n.setWorkerSmsSentAt(LocalDateTime.now(IST_ZONE));

                notificationAnalyticsService.recordAuditEvent(
                        n.getId(),
                        "WORKER_SMS_SENT",
                        "06:00 PM Worker SMS Escalation Sent to " + workerPhone,
                        "System"
                );

                chickenRepository.findById(n.getChickenId()).ifPresent(hen -> {
                    chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                            .chicken(hen)
                            .title("Worker SMS Sent")
                            .description("06:00 PM Cutoff Alert: Sent SMS notification to Assigned Worker (" + workerPhone + ").")
                            .eventType("WORKER_SMS_SENT")
                            .moduleName("EGG_COLLECTION")
                            .relatedEntityId(n.getId())
                            .createdBy("System")
                            .build());
                });
            }

            EggCollectionNotification saved = eggCollectionNotificationRepository.save(n);

            reminderHistoryService.logReminderEvent(
                    saved,
                    "system",
                    "System",
                    "N/A",
                    "ESCALATED",
                    "06:00 PM cutoff escalation & Worker SMS triggered"
            );
        }
    }

    @Override
    @Transactional
    public void process07PMManagerEmailAlert() {
        log.info("Executing 07:00 PM IST escalation check for unresolved worker tasks");
        LocalDate today = LocalDate.now(IST_ZONE);

        // 1. Query CURRENT Database State for unresolved notifications past 06 PM escalation
        List<EggCollectionNotification> unresolvedAt07PM = eggCollectionNotificationRepository.findByNotificationDate(today).stream()
                .filter(n -> n.getWorkerSmsSentAt() != null) // Worker SMS was sent at 06 PM
                .filter(n -> !"COMPLETED".equalsIgnoreCase(n.getStatus()) && !"NO_EGG".equalsIgnoreCase(n.getStatus())) // Worker STILL HAS NOT UPDATED
                .filter(n -> eggRecordRepository.findByHenIdAndRecordDate(n.getChickenId(), today).isEmpty()) // No egg record created!
                .toList();

        if (unresolvedAt07PM.isEmpty()) {
            log.info("07:00 PM Check: All workers updated today's egg collection between 06:00 PM and 07:00 PM. No further escalation needed.");
            return;
        }

        // 2. Dispatch Manager SMS & Manager Email for each unresolved hen
        for (EggCollectionNotification n : unresolvedAt07PM) {
            String workerEmail = n.getAssignedWorkerEmail() != null ? n.getAssignedWorkerEmail() : "worker@farm.com";
            User workerUser = userRepository.findByEmail(workerEmail).orElse(null);
            String workerName = workerUser != null ? workerUser.getFullName() : "Assigned Worker";

            // Manager SMS
            if (n.getManagerSmsSentAt() == null) {
                User managerUser = userRepository.findAll().stream()
                        .filter(u -> u.getRole() == Role.SUPER_ADMIN || u.getRole() == Role.USER)
                        .findFirst().orElse(null);
                String managerPhone = (managerUser != null && managerUser.getPhoneNumber() != null) ? managerUser.getPhoneNumber() : "9876543210";

                String managerSmsBody = String.format(
                        "Smart Poultry Escalation:\nEgg collection for Hen %s (%s) at Smart Poultry Farm remains unresolved after 06 PM worker escalation.\nAssigned worker: %s.\nPlease review immediately.",
                        n.getHenName() != null ? n.getHenName() : "Hen",
                        n.getHenCode() != null ? n.getHenCode() : "N/A",
                        workerName
                );

                smsService.sendSms(managerPhone, managerSmsBody, "FARM_MANAGER");
                n.setManagerSmsSentAt(LocalDateTime.now(IST_ZONE));

                notificationAnalyticsService.recordAuditEvent(
                        n.getId(),
                        "MANAGER_SMS_SENT",
                        "07:00 PM Manager SMS Escalation Sent to " + managerPhone,
                        "System"
                );
            }

            // Manager Email
            if (n.getManagerEmailSentAt() == null) {
                n.setManagerEmailSentAt(LocalDateTime.now(IST_ZONE));
                n.setManagerEmailedAt(LocalDateTime.now(IST_ZONE));

                String managerSubject = "URGENT: Unresolved Egg Collection - " + n.getHenCode();
                String managerBody = String.format(
                        "Attention Farm Manager,\n\n"
                                + "Egg collection task for Hen %s (%s) remains unresolved past the 06:00 PM worker escalation cutoff.\n\n"
                                + "Farm Name: Smart Poultry Farm\n"
                                + "Hen Code: %s\n"
                                + "Breed: %s\n"
                                + "Assigned Worker: %s (%s)\n"
                                + "Collection Date: %s\n"
                                + "Current Status: %s\n"
                                + "06:00 PM Escalation Time: %s\n\n"
                                + "Please review the Smart Poultry Management Dashboard to take immediate action.",
                        n.getHenName() != null ? n.getHenName() : "Hen",
                        n.getHenCode(),
                        n.getHenCode(),
                        n.getBreed(),
                        workerName,
                        workerEmail,
                        n.getNotificationDate(),
                        n.getStatus(),
                        n.getEscalatedAt() != null ? n.getEscalatedAt().format(DateTimeFormatter.ofPattern("hh:mm a")) : "06:00 PM"
                );

                userRepository.findAll().forEach(u -> emailService.sendEscalationEmail(u.getEmail(), managerSubject, managerBody));
            }

            eggCollectionNotificationRepository.save(n);
        }

        // 3. Consolidated Email ONLY to Primary Owner
        List<EggCollectionNotification> ownerPendingList = unresolvedAt07PM.stream()
                .filter(n -> n.getOwnerEmailSentAt() == null)
                .toList();

        if (!ownerPendingList.isEmpty()) {
            StringBuilder henListBuilder = new StringBuilder();
            int idx = 1;
            for (EggCollectionNotification n : ownerPendingList) {
                henListBuilder.append(String.format("%d. Hen %s (%s) | Breed: %s | Worker: %s | Status: %s\n",
                        idx++,
                        n.getHenCode(),
                        n.getHenName() != null ? n.getHenName() : "Hen",
                        n.getBreed(),
                        n.getAssignedWorkerEmail() != null ? n.getAssignedWorkerEmail() : "worker@farm.com",
                        n.getStatus()));
            }

            String ownerSubject = "Smart Poultry Alert: Unresolved Egg Collection Escalation Report";
            String ownerBody = String.format(
                    "Attention Primary Owner,\n\n"
                            + "The following %d daily egg collection task(s) remain UNRESOLVED at 07:00 PM IST after worker escalation:\n\n"
                            + "%s\n"
                            + "Farm Name: Smart Poultry Farm\n"
                            + "Escalation Level: 07:00 PM Executive Level Escalation\n"
                            + "Required Action: Please review farm manager and worker performance on the dashboard.\n",
                    ownerPendingList.size(),
                    henListBuilder.toString()
            );

            User ownerUser = userRepository.findAll().stream().findFirst().orElse(null);
            String ownerEmail = ownerUser != null ? ownerUser.getEmail() : "owner@farm.com";

            emailService.sendEscalationEmail(ownerEmail, ownerSubject, ownerBody);

            for (EggCollectionNotification n : ownerPendingList) {
                n.setOwnerEmailSentAt(LocalDateTime.now(IST_ZONE));
                eggCollectionNotificationRepository.save(n);

                notificationAnalyticsService.recordAuditEvent(
                        n.getId(),
                        "OWNER_CONSOLIDATED_EMAIL_SENT",
                        "07:00 PM Consolidated Owner Email Sent to " + ownerEmail,
                        "System"
                );
            }

            log.info("CONSOLIDATED OWNER EMAIL: Sent 1 consolidated email for {} unresolved hen(s) to Primary Owner ({})",
                    ownerPendingList.size(), ownerEmail);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public EggNotificationDTOs.EggNotificationReportDTO getNotificationReport(String status, String startDate, String endDate) {
        log.info("Generating Egg Collection Notification Report. Status filter: {}", status);

        List<EggCollectionNotification> all = eggCollectionNotificationRepository.findAll();

        List<EggNotificationDTOs.EggNotificationResponse> dtoList = all.stream()
                .filter(n -> {
                    if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status)) {
                        return n.getStatus().equalsIgnoreCase(status.trim());
                    }
                    return true;
                })
                .map(this::toResponse)
                .toList();

        long pending = all.stream().filter(n -> "PENDING".equalsIgnoreCase(n.getStatus())).count();
        long completed = all.stream().filter(n -> "COMPLETED".equalsIgnoreCase(n.getStatus())).count();
        long noEgg = all.stream().filter(n -> "NO_EGG".equalsIgnoreCase(n.getStatus())).count();
        long escalated = all.stream().filter(n -> "ESCALATED".equalsIgnoreCase(n.getStatus())).count();

        return EggNotificationDTOs.EggNotificationReportDTO.builder()
                .reportTitle("Egg Collection Notification & Escalation Report")
                .totalNotifications((long) dtoList.size())
                .pendingCount(pending)
                .completedCount(completed)
                .noEggCount(noEgg)
                .escalatedCount(escalated)
                .notifications(dtoList)
                .build();
    }

    private String formatDurationLabel(int mins) {
        if (mins == 30) return "30 Minutes";
        if (mins == 60) return "1 Hour";
        if (mins == 120) return "2 Hours";
        if (mins == 180) return "3 Hours";
        if (mins == 240) return "4 Hours";
        if (mins == 300) return "5 Hours";
        return mins + " Minutes";
    }

    private EggNotificationDTOs.EggNotificationResponse toResponse(EggCollectionNotification n) {
        boolean isRescheduledActive = n.getRescheduledUntil() != null && n.getRescheduledUntil().isAfter(LocalDateTime.now(IST_ZONE));

        return EggNotificationDTOs.EggNotificationResponse.builder()
                .id(n.getId())
                .chickenId(n.getChickenId())
                .henCode(n.getHenCode())
                .henName(n.getHenName())
                .breed(n.getBreed())
                .photoUrl(n.getPhotoUrl())
                .henAgeInWeeks(42)
                .currentBatchCode("EB-2026-001")
                .currentEggCount(12)
                .notificationDate(n.getNotificationDate())
                .status(n.getStatus())
                .noEggReason(n.getNoEggReason())
                .healthyEggs(n.getHealthyEggs())
                .brokenEggs(n.getBrokenEggs())
                .damagedEggs(n.getDamagedEggs())
                .remarks(n.getRemarks())
                .rescheduledUntil(n.getRescheduledUntil())
                .isRescheduledActive(isRescheduledActive)
                .reminderCount(n.getReminderCount() != null ? n.getReminderCount() : 0)
                .lastRescheduledBy(n.getLastRescheduledBy())
                .maxRemindersBeforeEscalation(n.getMaxRemindersBeforeEscalation() != null ? n.getMaxRemindersBeforeEscalation() : 3)
                .assignedWorkerEmail(n.getAssignedWorkerEmail() != null ? n.getAssignedWorkerEmail() : "worker@farm.com")
                .createdAt(n.getCreatedAt())
                .build();
    }
}
