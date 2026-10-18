package com.poultry.backend.service.impl;

import com.poultry.backend.dto.EggCollectionQueueDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.EggCollectionQueueService;
import com.poultry.backend.service.ReminderHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EggCollectionQueueServiceImpl implements EggCollectionQueueService {

    private static final java.time.ZoneId IST_ZONE = java.time.ZoneId.of("Asia/Kolkata");

    private final EggCollectionQueueRepository eggCollectionQueueRepository;
    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final ChickenRepository chickenRepository;
    private final EggCollectionRepository eggCollectionRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final ReminderHistoryService reminderHistoryService;
    private final EggRecordRepository eggRecordRepository;
    private final BreedingPairRepository breedingPairRepository;
    private final IncubatorBatchRepository incubatorBatchRepository;
    private final com.poultry.backend.service.PoultryLifecycleService poultryLifecycleService;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;

    @Override
    @Transactional
    public EggCollectionQueueDTOs.EggQueueSummaryResponse getTodayQueue(String currentUser) {
        LocalDate today = LocalDate.now(IST_ZONE);

        // Ensure today's queue is generated & synchronized with eligible laying hens
        generateTodayQueue();

        purgeIneligibleBroodingHensFromQueue(today);

        List<EggCollectionQueueItem> items = eggCollectionQueueRepository.findByQueueDate(today);

        // Auto-check 06:00 PM cutoff escalation window if current time past 18:00
        if (LocalTime.now(IST_ZONE).isAfter(LocalTime.of(18, 0))) {
            for (EggCollectionQueueItem item : items) {
                if ("PENDING".equalsIgnoreCase(item.getStatus()) && eggRecordRepository.findByHenIdAndRecordDate(item.getChickenId(), today).isEmpty()) {
                    item.setStatus("ESCALATED");
                    eggCollectionQueueRepository.save(item);
                    eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(item.getChickenId(), today)
                            .ifPresent(n -> {
                                n.setStatus("ESCALATED");
                                n.setEscalatedToWorker(true);
                                n.setEscalatedAt(LocalDateTime.now(IST_ZONE));
                                eggCollectionNotificationRepository.save(n);
                            });
                }
            }
        }

        return buildSummaryResponse(today, eggCollectionQueueRepository.findByQueueDate(today));
    }

    private void purgeIneligibleBroodingHensFromQueue(LocalDate date) {
        List<EggCollectionQueueItem> queueItems = eggCollectionQueueRepository.findByQueueDate(date);
        List<IncubatorBatch> activeIncubators = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .toList();

        for (EggCollectionQueueItem item : queueItems) {
            Long henId = item.getChickenId();
            if (henId == null) continue;
            Chicken hen = chickenRepository.findById(henId).orElse(null);
            if (hen == null) {
                eggCollectionQueueRepository.delete(item);
                continue;
            }

            HenLifecycleStage stage = poultryLifecycleService.deriveLifecycleStage(hen);
            boolean isBroodingOrGrowing = stage == HenLifecycleStage.HATCHING || stage == HenLifecycleStage.CHICK_GROWTH ||
                    hen.getStatus() == ChickenStatus.BROODER ||
                    activeIncubators.stream().anyMatch(b ->
                            (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(henId)) ||
                            (b.getSourceHen() != null && b.getSourceHen().getId().equals(henId)) ||
                            (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(henId))
                    );

            if (isBroodingOrGrowing || stage != HenLifecycleStage.EGG_COLLECTION) {
                eggCollectionQueueRepository.delete(item);
                eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(henId, date)
                        .ifPresent(eggCollectionNotificationRepository::delete);
            }
        }
    }

    private List<Chicken> getEligibleLayingHens(LocalDate today) {
        // Only hens in genuine active EGG_COLLECTION lifecycle stage
        List<EggCollection> activeCollections = eggCollectionRepository.findByStatus(EggCollectionStatus.ACTIVE);

        java.util.Map<Long, Chicken> eligibleMap = new java.util.LinkedHashMap<>();

        for (EggCollection ec : activeCollections) {
            Chicken hen = ec.getFemaleChicken();
            if (hen != null && hen.getStatus() == ChickenStatus.ACTIVE && hen.getGender() == Gender.FEMALE
                    && hen.getCategory() != ChickenCategory.CHICK && hen.getCategory() != ChickenCategory.ROOSTER) {
                HenLifecycleStage stage = poultryLifecycleService.deriveLifecycleStage(hen);
                if (stage == HenLifecycleStage.EGG_COLLECTION) {
                    eligibleMap.put(hen.getId(), hen);
                }
            }
        }

        return new ArrayList<>(eligibleMap.values());
    }

    @Override
    @Transactional
    public synchronized EggCollectionQueueDTOs.EggQueueSummaryResponse generateTodayQueue() {
        LocalDate today = LocalDate.now(IST_ZONE);
        log.info("Generating Daily Egg Collection Queue & Notifications for date: {}", today);

        purgeIneligibleBroodingHensFromQueue(today);

        List<Chicken> hens = getEligibleLayingHens(today);

        for (Chicken hen : hens) {
            syncHenQueueAndNotification(hen, today);
        }

        purgeIneligibleBroodingHensFromQueue(today);

        List<EggCollectionQueueItem> all = eggCollectionQueueRepository.findByQueueDate(today);
        return buildSummaryResponse(today, all);
    }

    @Override
    @Transactional
    public void syncHenToTodayQueue(Long henId) {
        if (henId == null) return;
        LocalDate today = LocalDate.now(IST_ZONE);
        Chicken hen = chickenRepository.findById(henId).orElse(null);
        if (hen == null || hen.getStatus() == ChickenStatus.BROODER || hen.getStatus() != ChickenStatus.ACTIVE || hen.getGender() != Gender.FEMALE
                || hen.getCategory() == ChickenCategory.CHICK || hen.getCategory() == ChickenCategory.ROOSTER) {
            eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, henId).ifPresent(eggCollectionQueueRepository::delete);
            eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(henId, today).ifPresent(eggCollectionNotificationRepository::delete);
            return;
        }

        List<IncubatorBatch> activeIncubators = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .toList();

        boolean isBrooding = activeIncubators.stream().anyMatch(b ->
                (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(henId)) ||
                (b.getSourceHen() != null && b.getSourceHen().getId().equals(henId)) ||
                (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(henId))
        );

        if (isBrooding) {
            eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, henId).ifPresent(eggCollectionQueueRepository::delete);
            eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(henId, today).ifPresent(eggCollectionNotificationRepository::delete);
            return;
        }

        // Check if hen has active collection or active pairing
        boolean hasActiveCol = eggCollectionRepository.findAll((root, query, cb) ->
                cb.and(
                        cb.equal(root.get("femaleChicken").get("id"), henId),
                        cb.equal(root.get("status"), EggCollectionStatus.ACTIVE)
                )
        ).size() > 0;

        boolean hasActivePair = breedingPairRepository.findByFemaleChickenIdAndStatusIn(
                henId, List.of(PairStatus.TRANSFERRED, PairStatus.READY_FOR_EGG_LAYING, PairStatus.ACTIVE)
        ).size() > 0;

        if (!hasActiveCol && !hasActivePair && (eggCollectionRepository.count() > 0 || breedingPairRepository.count() > 0)) {
            log.info("Hen ID {} does not have active laying collection or pair. Skipping sync.", henId);
            return;
        }

        syncHenQueueAndNotification(hen, today);
    }

    private void syncHenQueueAndNotification(Chicken hen, LocalDate today) {
        String breedStr = hen.getBreed() != null ? hen.getBreed().name() : "Country";
        String henCodeStr = hen.getChickenCode() != null ? hen.getChickenCode() : String.valueOf(hen.getId());

        // Resolve active pairing information
        List<BreedingPair> pairs = breedingPairRepository.findByFemaleChickenIdAndStatusIn(
                hen.getId(),
                List.of(PairStatus.TRANSFERRED, PairStatus.READY_FOR_EGG_LAYING, PairStatus.ACTIVE)
        );
        BreedingPair pair = !pairs.isEmpty() ? pairs.get(0) : null;
        String pairingCode = pair != null ? pair.getPairCode() : "PAIR-" + henCodeStr;
        LocalDate layingStartDate = pair != null && pair.getEggLayingStartedAt() != null 
                ? pair.getEggLayingStartedAt().toLocalDate() 
                : (pair != null && pair.getExpectedEggLayingDate() != null
                        ? pair.getExpectedEggLayingDate()
                        : (pair != null && pair.getStartDate() != null
                                ? pair.getStartDate().plusDays(farmLifecycleRulesService.getPairingToEggLayingDays(hen.getFarmId()))
                                : today));
        int totalHenEggs = (int) eggRecordRepository.sumTotalEggsByHenId(hen.getId());

        java.util.Optional<EggRecord> todayRecordOpt = eggRecordRepository.findByHenIdAndRecordDate(hen.getId(), today);
        boolean hasTodayRecord = todayRecordOpt.isPresent();
        EggRecord record = todayRecordOpt.orElse(null);

        int healthyCount = record != null ? Math.max(0, (record.getNumberOfEggs() != null ? record.getNumberOfEggs() : 0) - (record.getDamagedEggs() != null ? record.getDamagedEggs() : 0)) : 0;
        int damagedCount = record != null ? (record.getDamagedEggs() != null ? record.getDamagedEggs() : 0) : 0;
        LocalDateTime completedAt = hasTodayRecord ? (record.getCreatedAt() != null ? record.getCreatedAt() : LocalDateTime.now(IST_ZONE)) : null;

        // 1. Sync Queue Item
        java.util.Optional<EggCollectionQueueItem> queueItemOpt = eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, hen.getId());
        if (queueItemOpt.isPresent()) {
            EggCollectionQueueItem existing = queueItemOpt.get();
            existing.setPairingCode(pairingCode);
            existing.setEggLayingStartDate(layingStartDate);
            existing.setCurrentEggCount(totalHenEggs);
            if (hasTodayRecord) {
                existing.setStatus("COMPLETED");
                existing.setHealthyEggs(healthyCount);
                existing.setDamagedEggs(damagedCount);
                existing.setCompletedAt(completedAt);
            }
            eggCollectionQueueRepository.save(existing);
        } else {
            String initialStatus = hasTodayRecord ? "COMPLETED" : "PENDING";
            try {
                EggCollectionQueueItem item = EggCollectionQueueItem.builder()
                        .queueDate(today)
                        .chickenId(hen.getId())
                        .henCode(hen.getChickenCode())
                        .henName(hen.getName() != null ? hen.getName() : "Hen " + hen.getChickenCode())
                        .breed(breedStr)
                        .photoUrl(hen.getPhotoUrl())
                        .pairingCode(pairingCode)
                        .eggLayingStartDate(layingStartDate)
                        .currentEggCount(totalHenEggs)
                        .status(initialStatus)
                        .healthyEggs(hasTodayRecord ? healthyCount : null)
                        .damagedEggs(hasTodayRecord ? damagedCount : null)
                        .completedAt(completedAt)
                        .assignedWorkerEmail("worker@farm.com")
                        .build();
                item = eggCollectionQueueRepository.save(item);

                chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                        .chicken(hen)
                        .title("Added To Queue")
                        .description("Hen added to Daily Egg Collection Queue for " + today + " (Status: " + initialStatus + ")")
                        .eventType("ADDED_TO_QUEUE")
                        .moduleName("EGG_COLLECTION")
                        .relatedEntityId(item.getId())
                        .createdBy("System")
                        .build());
            } catch (org.springframework.dao.DataIntegrityViolationException e) {
                log.info("Queue item already created concurrently for henId: {} on date: {}", hen.getId(), today);
                eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, hen.getId());
            }
        }

        // 2. Sync Notification Record
        java.util.Optional<EggCollectionNotification> notifOpt = eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(hen.getId(), today);
        if (notifOpt.isPresent()) {
            EggCollectionNotification existingNotif = notifOpt.get();
            if (hasTodayRecord) {
                existingNotif.setStatus("COMPLETED");
                existingNotif.setHealthyEggs(healthyCount);
                existingNotif.setDamagedEggs(damagedCount);
                existingNotif.setCompletedAt(completedAt);
                eggCollectionNotificationRepository.save(existingNotif);
            }
        } else {
            String initialStatus = hasTodayRecord ? "COMPLETED" : "PENDING";
            try {
                EggCollectionNotification notification = EggCollectionNotification.builder()
                        .chickenId(hen.getId())
                        .henCode(hen.getChickenCode())
                        .henName(hen.getName() != null ? hen.getName() : "Hen " + hen.getChickenCode())
                        .breed(breedStr)
                        .photoUrl(hen.getPhotoUrl())
                        .notificationDate(today)
                        .status(initialStatus)
                        .healthyEggs(hasTodayRecord ? healthyCount : null)
                        .damagedEggs(hasTodayRecord ? damagedCount : null)
                        .completedAt(completedAt)
                        .reminderCount(0)
                        .escalationCount(0)
                        .maxRemindersBeforeEscalation(3)
                        .assignedWorkerEmail("worker@farm.com")
                        .build();
                eggCollectionNotificationRepository.save(notification);
            } catch (org.springframework.dao.DataIntegrityViolationException e) {
                log.info("Notification already created concurrently for henId: {} on date: {}", hen.getId(), today);
            }
        }
    }

    private EggCollectionQueueItem findOrResolveQueueItem(Long itemId) {
        if (itemId == null) {
            throw new NotFoundException("Queue Item or Chicken ID cannot be null");
        }
        LocalDate today = LocalDate.now(IST_ZONE);

        // 1. Try finding queue item directly by queue item primary key ID for today
        Optional<EggCollectionQueueItem> byQueueId = eggCollectionQueueRepository.findById(itemId);
        if (byQueueId.isPresent() && today.equals(byQueueId.get().getQueueDate())) {
            return byQueueId.get();
        }

        // 2. Try finding existing queue item by chickenId for today
        Optional<EggCollectionQueueItem> byChicken = eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, itemId);
        if (byChicken.isPresent()) {
            return byChicken.get();
        }

        // 3. Try finding chicken by DB ID directly and resolve or create queue item for this hen
        Optional<Chicken> henOpt = chickenRepository.findById(itemId);
        if (henOpt.isPresent()) {
            Chicken hen = henOpt.get();
            Optional<EggCollectionQueueItem> todayForChicken = eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, hen.getId());
            if (todayForChicken.isPresent()) {
                return todayForChicken.get();
            }

            syncHenQueueAndNotification(hen, today);
            return eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, hen.getId())
                    .orElseThrow(() -> new NotFoundException("Could not resolve queue item for hen ID: " + itemId));
        }

        throw new NotFoundException("Queue item or Chicken not found with ID: " + itemId);
    }

    private EggCollectionQueueItem findOrResolveQueueItemByIdentifier(String identifier) {
        if (identifier == null || identifier.trim().isEmpty()) {
            throw new NotFoundException("Identifier cannot be null or empty");
        }
        String clean = identifier.trim();
        LocalDate today = LocalDate.now(IST_ZONE);

        // First check by henCode in today's queue items
        Optional<EggCollectionQueueItem> queueMatch = eggCollectionQueueRepository.findByQueueDate(today).stream()
                .filter(i -> clean.equalsIgnoreCase(i.getHenCode()))
                .findFirst();
        if (queueMatch.isPresent()) {
            return queueMatch.get();
        }

        // Second check chicken by chickenCode or numeric ID
        Optional<Chicken> henOpt = chickenRepository.findByChickenCode(clean);
        if (henOpt.isEmpty() && clean.matches("\\d+")) {
            henOpt = chickenRepository.findById(Long.parseLong(clean));
        }
        if (henOpt.isPresent()) {
            return findOrResolveQueueItem(henOpt.get().getId());
        }

        if (clean.matches("\\d+")) {
            return findOrResolveQueueItem(Long.parseLong(clean));
        }

        throw new NotFoundException("Queue item or Chicken not found with identifier: " + clean);
    }

    @Override
    @Transactional
    public EggCollectionQueueDTOs.EggQueueItemResponse confirmQueueItemByIdentifier(String identifier, EggCollectionQueueDTOs.ConfirmQueueItemRequest request, String currentUser) {
        EggCollectionQueueItem item = findOrResolveQueueItemByIdentifier(identifier);
        return confirmQueueItem(item.getId(), request, currentUser);
    }

    @Override
    @Transactional
    public EggCollectionQueueDTOs.EggQueueItemResponse noEggQueueItemByIdentifier(String identifier, EggCollectionQueueDTOs.NoEggQueueItemRequest request, String currentUser) {
        EggCollectionQueueItem item = findOrResolveQueueItemByIdentifier(identifier);
        return noEggQueueItem(item.getId(), request, currentUser);
    }

    @Override
    @Transactional
    public EggCollectionQueueDTOs.EggQueueItemResponse rescheduleQueueItemByIdentifier(String identifier, EggCollectionQueueDTOs.RescheduleQueueItemRequest request, String currentUser) {
        EggCollectionQueueItem item = findOrResolveQueueItemByIdentifier(identifier);
        return rescheduleQueueItem(item.getId(), request, currentUser);
    }

    @Override
    @Transactional
    public EggCollectionQueueDTOs.EggQueueItemResponse confirmQueueItem(Long itemId, EggCollectionQueueDTOs.ConfirmQueueItemRequest request, String currentUser) {
        EggCollectionQueueItem item = findOrResolveQueueItem(itemId);

        Chicken henCheck = chickenRepository.findById(item.getChickenId()).orElse(null);
        if (henCheck != null) {
            boolean isBrooding = henCheck.getStatus() == ChickenStatus.BROODER ||
                    incubatorBatchRepository.findAll().stream().anyMatch(b -> b.getStatus() == IncubatorStatus.ACTIVE &&
                            ((b.getBroodyHen() != null && b.getBroodyHen().getId().equals(henCheck.getId())) ||
                             (b.getSourceHen() != null && b.getSourceHen().getId().equals(henCheck.getId()))));
            if (isBrooding) {
                throw new ValidationException("This hen is currently brooding and is not available for egg collection.");
            }
        }

        LocalDateTime now = LocalDateTime.now(IST_ZONE);

        item.setStatus("COMPLETED");
        item.setHealthyEggs(request.getHealthyEggs());
        item.setBrokenEggs(request.getBrokenEggs() != null ? request.getBrokenEggs() : 0);
        item.setDamagedEggs(request.getDamagedEggs() != null ? request.getDamagedEggs() : 0);
        item.setRemarks(request.getRemarks());
        item.setCompletedAt(now);

        EggCollectionQueueItem saved = eggCollectionQueueRepository.save(item);

        // Sync Notification Entity
        eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(item.getChickenId(), item.getQueueDate())
                .ifPresent(n -> {
                    n.setStatus("COMPLETED");
                    n.setHealthyEggs(request.getHealthyEggs());
                    n.setBrokenEggs(request.getBrokenEggs() != null ? request.getBrokenEggs() : 0);
                    n.setDamagedEggs(request.getDamagedEggs() != null ? request.getDamagedEggs() : 0);
                    n.setRemarks(request.getRemarks());
                    n.setCompletedAt(now);
                    eggCollectionNotificationRepository.save(n);
                });

        Chicken hen = chickenRepository.findById(item.getChickenId()).orElse(null);
        if (hen != null) {
            int broken = request.getBrokenEggs() != null ? request.getBrokenEggs() : 0;
            int damaged = request.getDamagedEggs() != null ? request.getDamagedEggs() : 0;
            int totalCollected = request.getHealthyEggs() + broken + damaged;

            // Sync or Create EggRecord entity in egg_records
            EggRecord rec = eggRecordRepository.findByHenIdAndRecordDate(hen.getId(), item.getQueueDate())
                    .map(existing -> {
                        existing.setNumberOfEggs(totalCollected);
                        existing.setDamagedEggs(broken + damaged);
                        existing.setRemarks(request.getRemarks());
                        return existing;
                    })
                    .orElseGet(() -> EggRecord.builder()
                            .hen(hen)
                            .recordDate(item.getQueueDate())
                            .numberOfEggs(totalCollected)
                            .damagedEggs(broken + damaged)
                            .remarks(request.getRemarks() != null ? request.getRemarks() : "Confirmed via Daily Queue")
                            .build());
            eggRecordRepository.save(rec);

            long totalHenEggs = eggRecordRepository.sumTotalEggsByHenId(hen.getId());
            EggCollection activeCol = eggCollectionRepository.findByFemaleChickenIdAndStatus(hen.getId(), EggCollectionStatus.ACTIVE).orElse(null);
            if (activeCol != null) {
                activeCol.setTodayEggCount(totalCollected);
                activeCol.setTotalEggCount((int) totalHenEggs);
                eggCollectionRepository.save(activeCol);
            } else {
                EggCollection collection = EggCollection.builder()
                        .femaleChicken(hen)
                        .eggLayingStartedDate(item.getQueueDate())
                        .todayEggCount(totalCollected)
                        .totalEggCount((int) totalHenEggs)
                        .status(EggCollectionStatus.ACTIVE)
                        .remarks(request.getRemarks())
                        .build();
                eggCollectionRepository.save(collection);
            }

            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Egg Collection Completed")
                    .description("Confirmed collection of " + request.getHealthyEggs() + " healthy eggs from daily queue.")
                    .eventType("EGG_COLLECTION_COMPLETED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "Worker")
                    .build());
        }

        return toResponse(saved);
    }

    @Override
    @Transactional
    public EggCollectionQueueDTOs.EggQueueItemResponse noEggQueueItem(Long itemId, EggCollectionQueueDTOs.NoEggQueueItemRequest request, String currentUser) {
        EggCollectionQueueItem item = findOrResolveQueueItem(itemId);

        Chicken henCheck = chickenRepository.findById(item.getChickenId()).orElse(null);
        if (henCheck != null) {
            boolean isBrooding = henCheck.getStatus() == ChickenStatus.BROODER ||
                    incubatorBatchRepository.findAll().stream().anyMatch(b -> b.getStatus() == IncubatorStatus.ACTIVE &&
                            ((b.getBroodyHen() != null && b.getBroodyHen().getId().equals(henCheck.getId())) ||
                             (b.getSourceHen() != null && b.getSourceHen().getId().equals(henCheck.getId()))));
            if (isBrooding) {
                throw new ValidationException("This hen is currently brooding and is not available for egg collection.");
            }
        }

        LocalDateTime now = LocalDateTime.now(IST_ZONE);

        item.setStatus("NO_EGG");
        item.setNoEggReason(request.getReason());
        item.setRemarks(request.getRemarks());
        item.setCompletedAt(now);

        EggCollectionQueueItem saved = eggCollectionQueueRepository.save(item);

        // Sync Notification Entity
        eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(item.getChickenId(), item.getQueueDate())
                .ifPresent(n -> {
                    n.setStatus("NO_EGG");
                    n.setNoEggReason(request.getReason());
                    n.setRemarks(request.getRemarks());
                    n.setCompletedAt(now);
                    eggCollectionNotificationRepository.save(n);
                });

        chickenRepository.findById(item.getChickenId()).ifPresent(hen -> {
            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Egg Collection Skipped")
                    .description("No egg laid today. Reason recorded: " + request.getReason())
                    .eventType("EGG_COLLECTION_SKIPPED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "Worker")
                    .build());
        });

        return toResponse(saved);
    }

    @Override
    @Transactional
    public EggCollectionQueueDTOs.EggQueueItemResponse rescheduleQueueItem(Long itemId, EggCollectionQueueDTOs.RescheduleQueueItemRequest request, String currentUser) {
        EggCollectionQueueItem item = findOrResolveQueueItem(itemId);

        LocalDateTime rescheduledTime = LocalDateTime.now(IST_ZONE).plusMinutes(request.getDurationMinutes());

        item.setStatus("RESCHEDULED");
        item.setRescheduledUntil(rescheduledTime);

        EggCollectionQueueItem saved = eggCollectionQueueRepository.save(item);

        // Sync Notification Entity
        eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(item.getChickenId(), item.getQueueDate())
                .ifPresent(n -> {
                    n.setStatus("RESCHEDULED");
                    n.setRescheduledUntil(rescheduledTime);
                    n.setReminderCount((n.getReminderCount() != null ? n.getReminderCount() : 0) + 1);
                    n.setLastRescheduledBy(currentUser != null ? currentUser : "Worker");
                    eggCollectionNotificationRepository.save(n);
                });

        chickenRepository.findById(item.getChickenId()).ifPresent(hen -> {
            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Reminder Rescheduled")
                    .description("Egg collection reminder rescheduled for " + request.getDurationMinutes() + " minutes.")
                    .eventType("REMINDER_RESCHEDULED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "Worker")
                    .build());
        });

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public EggCollectionQueueDTOs.EggQueueSummaryResponse getQueueReport(String status, String breed) {
        LocalDate today = LocalDate.now();
        List<EggCollectionQueueItem> items = eggCollectionQueueRepository.findByQueueDate(today).stream()
                .filter(i -> {
                    if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status)) {
                        return i.getStatus().equalsIgnoreCase(status.trim());
                    }
                    return true;
                })
                .filter(i -> {
                    if (breed != null && !breed.trim().isEmpty() && !"ALL".equalsIgnoreCase(breed)) {
                        return i.getBreed() != null && i.getBreed().equalsIgnoreCase(breed.trim());
                    }
                    return true;
                })
                .toList();

        return buildSummaryResponse(today, items);
    }

    private EggCollectionQueueDTOs.EggQueueSummaryResponse buildSummaryResponse(LocalDate today, List<EggCollectionQueueItem> items) {
        // Defensive deduplication by chickenId within the same date, preserving the latest/completed item
        java.util.Map<Long, EggCollectionQueueItem> uniqueMap = new java.util.LinkedHashMap<>();
        for (EggCollectionQueueItem item : items) {
            Long cId = item.getChickenId();
            if (!uniqueMap.containsKey(cId) || "COMPLETED".equalsIgnoreCase(item.getStatus())) {
                uniqueMap.put(cId, item);
            }
        }
        List<EggCollectionQueueItem> uniqueItems = new java.util.ArrayList<>(uniqueMap.values());

        long total = uniqueItems.size();
        long pending = uniqueItems.stream().filter(i -> "PENDING".equalsIgnoreCase(i.getStatus())).count();
        long completed = uniqueItems.stream().filter(i -> "COMPLETED".equalsIgnoreCase(i.getStatus())).count();
        long rescheduled = uniqueItems.stream().filter(i -> "RESCHEDULED".equalsIgnoreCase(i.getStatus())).count();
        long escalated = uniqueItems.stream().filter(i -> "ESCALATED".equalsIgnoreCase(i.getStatus())).count();

        double rate = total > 0 ? ((double) completed / total) * 100.0 : 0.0;

        List<EggCollectionQueueDTOs.EggQueueItemResponse> sortedResponses = uniqueItems.stream()
                .sorted(Comparator.comparingInt(this::getPriorityWeight))
                .map(this::toResponse)
                .toList();

        return EggCollectionQueueDTOs.EggQueueSummaryResponse.builder()
                .queueDate(today)
                .totalHens(total)
                .pendingCount(pending)
                .completedCount(completed)
                .rescheduledCount(rescheduled)
                .escalatedCount(escalated)
                .completionRatePercentage(Math.round(rate * 10.0) / 10.0)
                .items(sortedResponses)
                .build();
    }

    private int getPriorityWeight(EggCollectionQueueItem item) {
        return switch (item.getStatus().toUpperCase()) {
            case "PENDING" -> 1;
            case "ESCALATED" -> 2;
            case "RESCHEDULED" -> 3;
            case "COMPLETED" -> 4;
            default -> 5;
        };
    }

    private EggCollectionQueueDTOs.EggQueueItemResponse toResponse(EggCollectionQueueItem i) {
        boolean isRescheduledActive = i.getRescheduledUntil() != null && i.getRescheduledUntil().isAfter(LocalDateTime.now());
        return EggCollectionQueueDTOs.EggQueueItemResponse.builder()
                .id(i.getId())
                .queueDate(i.getQueueDate())
                .chickenId(i.getChickenId())
                .henCode(i.getHenCode())
                .henName(i.getHenName())
                .breed(i.getBreed())
                .photoUrl(i.getPhotoUrl())
                .pairingCode(i.getPairingCode())
                .eggLayingStartDate(i.getEggLayingStartDate())
                .currentEggCount(i.getCurrentEggCount())
                .status(i.getStatus())
                .noEggReason(i.getNoEggReason())
                .healthyEggs(i.getHealthyEggs())
                .brokenEggs(i.getBrokenEggs())
                .damagedEggs(i.getDamagedEggs())
                .remarks(i.getRemarks())
                .assignedWorkerEmail(i.getAssignedWorkerEmail())
                .rescheduledUntil(i.getRescheduledUntil())
                .isRescheduledActive(isRescheduledActive)
                .completedAt(i.getCompletedAt())
                .build();
    }
}
