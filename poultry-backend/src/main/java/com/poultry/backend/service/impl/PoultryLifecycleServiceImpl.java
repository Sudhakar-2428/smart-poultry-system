package com.poultry.backend.service.impl;

import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.PoultryLifecycleService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PoultryLifecycleServiceImpl implements PoultryLifecycleService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final ChickenRepository chickenRepository;
    private final BreedingPairRepository breedingPairRepository;
    private final EggCollectionRepository eggCollectionRepository;
    private final IncubatorBatchRepository incubatorBatchRepository;
    private final EggCollectionQueueRepository eggCollectionQueueRepository;
    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final EggRecordRepository eggRecordRepository;
    private final EggBatchRepository eggBatchRepository;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;

    private static final List<PairStatus> ACTIVE_PAIR_STATUSES = List.of(
            PairStatus.WAITING,
            PairStatus.ACTIVE,
            PairStatus.READY_FOR_EGG_LAYING
    );

    @PostConstruct
    public void onStartup() {
        try {
            log.info("Initializing and synchronizing all hen lifecycle states on system startup...");
            syncAllHensLifecycleStage();
        } catch (Exception e) {
            log.warn("Non-critical error during startup lifecycle synchronization: {}", e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public HenLifecycleStage deriveLifecycleStage(Chicken hen) {
        if (hen == null) {
            return null;
        }

        // Only female birds follow the hen lifecycle
        if (hen.getGender() != Gender.FEMALE) {
            return null;
        }

        // Dead, Sold, Inactive hens are not active in operational workflows
        if (hen.getStatus() == ChickenStatus.DEAD || hen.getStatus() == ChickenStatus.SOLD || hen.getStatus() == ChickenStatus.INACTIVE) {
            return null;
        }

        // 1. Biological Priority 1: Active Brood in Chick Growth
        // If the hen has chicks that are still WITH_MOTHER (not separated), she MUST be in CHICK_GROWTH
        List<Chicken> chicks = chickenRepository.findAll().stream()
                .filter(c -> c.getMotherId() != null && c.getMotherId().equals(hen.getId()))
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .filter(c -> c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                .toList();

        long unseparatedChicksCount = chicks.stream()
                .filter(c -> !"SEPARATED".equalsIgnoreCase(c.getChickStatus()) && c.getSeparationDate() == null)
                .count();

        if (unseparatedChicksCount > 0) {
            return HenLifecycleStage.CHICK_GROWTH;
        }

        // 2. Biological Priority 2: Active Hatching
        // If the hen is currently brooding eggs in an active incubator/hatching batch
        boolean isHatching = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .anyMatch(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                               (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())));

        if (isHatching) {
            return HenLifecycleStage.HATCHING;
        }

        // 3. Operational Priority 3: Active Egg Collection
        // Hen was transferred to egg collection from pairing and is actively collecting eggs
        boolean isEggCollecting = eggCollectionRepository.findAll((root, query, cb) ->
                cb.and(
                        cb.equal(root.get("femaleChicken").get("id"), hen.getId()),
                        cb.equal(root.get("status"), EggCollectionStatus.ACTIVE)
                )
        ).size() > 0;

        log.info("DERIVE_LIFECYCLE Hen {}: isEggCollecting={}", hen.getId(), isEggCollecting);
        if (isEggCollecting) {
            log.info("DERIVE_LIFECYCLE Hen {}: branch 3a (isEggCollecting)", hen.getId());
            return HenLifecycleStage.EGG_COLLECTION;
        }

        if (!isEggCollecting) {
            LocalDate latestBatchDate = incubatorBatchRepository.findAll().stream()
                    .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                                 (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())))
                    .map(b -> b.getCompletedDate() != null ? b.getCompletedDate() :
                              (b.getActualHatchDate() != null ? b.getActualHatchDate() : b.getStartDate()))
                    .filter(java.util.Objects::nonNull)
                    .max(LocalDate::compareTo)
                    .orElse(null);

            List<EggBatch> henBatches = eggBatchRepository.findBySourceHenId(hen.getId());
            boolean hasActiveEggBatch = henBatches.stream()
                    .filter(b -> b.getStatus() == EggBatchStatus.CREATED || b.getStatus() == EggBatchStatus.ACTIVE)
                    .filter(b -> b.getTotalEggs() != null && b.getTotalEggs() > 0)
                    .anyMatch(b -> latestBatchDate == null || (b.getBatchDate() != null && b.getBatchDate().isAfter(latestBatchDate)));

            if (hasActiveEggBatch) {
                return HenLifecycleStage.EGG_COLLECTION;
            }

            // If the hen previously had a hatch batch, previous egg records can NEVER put her back into Egg Collection.
            // She must go through Pairing -> Egg Laying again.
            // Only unhatched laying hens with recent eggs in the last 14 days enter Egg Collection via direct egg records.
            if (latestBatchDate == null) {
                List<BreedingPair> activePairs = breedingPairRepository.findByFemaleChickenIdAndStatusIn(
                        hen.getId(), ACTIVE_PAIR_STATUSES
                );
                if (activePairs.isEmpty()) {
                    LocalDate cutOff = LocalDate.now(IST_ZONE).minusDays(14);
                    long recentEggs = eggRecordRepository.findAll().stream()
                            .filter(r -> r.getHen() != null && r.getHen().getId().equals(hen.getId()))
                            .filter(r -> r.getRecordDate() != null && r.getRecordDate().isAfter(cutOff))
                            .count();
                    if (recentEggs > 0) {
                        return HenLifecycleStage.EGG_COLLECTION;
                    }
                }
            }
        }

        // 4. Operational Priority 4: Active Breeding Pair
        List<BreedingPair> activePairs = breedingPairRepository.findByFemaleChickenIdAndStatusIn(
                hen.getId(), ACTIVE_PAIR_STATUSES
        );

        if (!activePairs.isEmpty()) {
            BreedingPair pair = activePairs.get(0);
            LocalDate today = LocalDate.now(IST_ZONE);
            LocalDate startDate = pair.getStartDate() != null ? pair.getStartDate() : today;
            int waitingDays = farmLifecycleRulesService.getPairingToEggLayingDays(hen.getFarmId());
            boolean isAfterWaitingDays = !startDate.plusDays(waitingDays).isAfter(today);

            if (isAfterWaitingDays || pair.getStatus() == PairStatus.READY_FOR_EGG_LAYING) {
                return HenLifecycleStage.READY_FOR_EGG_LAYING;
            } else {
                return HenLifecycleStage.PAIRED;
            }
        }

        // 5. Default Base Point: Available for Pairing
        return HenLifecycleStage.AVAILABLE_FOR_PAIRING;
    }

    @Override
    @Transactional
    public HenLifecycleStage syncHenLifecycleStage(Long henId) {
        if (henId == null) return null;
        Chicken hen = chickenRepository.findById(henId).orElse(null);
        if (hen == null || hen.getGender() != Gender.FEMALE) {
            return null;
        }

        HenLifecycleStage derived = deriveLifecycleStage(hen);
        if (derived != null) {
            hen.setLifecycleStage(derived);

            // Clean up stale cross-module records based on authoritative derived stage
            if (derived == HenLifecycleStage.CHICK_GROWTH || derived == HenLifecycleStage.HATCHING || derived == HenLifecycleStage.AVAILABLE_FOR_PAIRING) {
                // Purge any stale active egg collections for this hen
                List<EggCollection> activeCollections = eggCollectionRepository.findAll((root, query, cb) ->
                        cb.and(
                                cb.equal(root.get("femaleChicken").get("id"), hen.getId()),
                                cb.equal(root.get("status"), EggCollectionStatus.ACTIVE)
                        )
                );
                for (EggCollection ec : activeCollections) {
                    ec.setStatus(EggCollectionStatus.COMPLETED);
                    eggCollectionRepository.save(ec);
                    log.info("Closed stale active EggCollection ID: {} for Hen: {} in stage {}", ec.getId(), hen.getChickenCode(), derived);
                }

                // Purge from egg collection queues
                LocalDate today = LocalDate.now(IST_ZONE);
                eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(today, hen.getId())
                        .ifPresent(eggCollectionQueueRepository::delete);
                eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(hen.getId(), today)
                        .ifPresent(eggCollectionNotificationRepository::delete);

                // Purge stale empty egg batches from previous cycles
                LocalDate latestBatchDate = incubatorBatchRepository.findAll().stream()
                        .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                                     (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())))
                        .map(b -> b.getCompletedDate() != null ? b.getCompletedDate() :
                                  (b.getActualHatchDate() != null ? b.getActualHatchDate() : b.getStartDate()))
                        .filter(java.util.Objects::nonNull)
                        .max(LocalDate::compareTo)
                        .orElse(null);

                List<EggBatch> staleBatches = eggBatchRepository.findBySourceHenId(hen.getId()).stream()
                        .filter(b -> b.getStatus() == EggBatchStatus.CREATED || b.getStatus() == EggBatchStatus.ACTIVE)
                        .filter(b -> (b.getTotalEggs() == null || b.getTotalEggs() == 0) ||
                                     (latestBatchDate != null && b.getBatchDate() != null && !b.getBatchDate().isAfter(latestBatchDate)))
                        .toList();
                for (EggBatch eb : staleBatches) {
                    eb.setStatus(EggBatchStatus.COMPLETED);
                    eggBatchRepository.save(eb);
                    log.info("Closed stale active EggBatch ID: {} ({}) for Hen: {} in stage {}", eb.getId(), eb.getBatchCode(), hen.getChickenCode(), derived);
                }
            }

            if (derived != HenLifecycleStage.HATCHING && hen.getStatus() == ChickenStatus.BROODER) {
                hen.setStatus(ChickenStatus.ACTIVE);
            }

            chickenRepository.save(hen);
        }

        return derived;
    }

    @Override
    @Transactional
    public void syncAllHensLifecycleStage() {
        log.info("Running system-wide hen lifecycle synchronization...");
        List<Chicken> females = chickenRepository.findAll().stream()
                .filter(c -> c.getGender() == Gender.FEMALE)
                .toList();

        for (Chicken hen : females) {
            try {
                syncHenLifecycleStage(hen.getId());
            } catch (Exception e) {
                log.warn("Failed to sync lifecycle for hen ID {}: {}", hen.getId(), e.getMessage());
            }
        }
        log.info("System-wide hen lifecycle synchronization completed for {} female birds.", females.size());
    }

    @Override
    @Transactional
    public boolean isHenEligibleForPairing(Long henId) {
        if (henId == null) return false;
        Chicken hen = chickenRepository.findById(henId).orElse(null);
        if (hen == null || hen.getGender() != Gender.FEMALE || hen.getStatus() != ChickenStatus.ACTIVE) {
            return false;
        }

        // Setting 10: Minimum Pairing Age Validation
        int minAge = farmLifecycleRulesService.getMinimumPairingAgeDays(hen.getFarmId());
        if (hen.getDateOfBirth() != null) {
            long ageDays = java.time.temporal.ChronoUnit.DAYS.between(hen.getDateOfBirth(), LocalDate.now(IST_ZONE));
            if (ageDays < minAge) {
                return false;
            }
        }

        HenLifecycleStage stage = deriveLifecycleStage(hen);
        if (stage != null && stage != hen.getLifecycleStage()) {
            hen.setLifecycleStage(stage);
            chickenRepository.save(hen);
        }
        return stage == HenLifecycleStage.AVAILABLE_FOR_PAIRING;
    }

    @Override
    @Transactional
    public List<Chicken> getHensEligibleForPairing() {
        List<Chicken> allFemales = chickenRepository.findAll().stream()
                .filter(c -> c.getGender() == Gender.FEMALE)
                .filter(c -> c.getStatus() == ChickenStatus.ACTIVE)
                .filter(c -> c.getCategory() != ChickenCategory.CHICK && c.getCategory() != ChickenCategory.ROOSTER)
                .toList();

        List<Chicken> eligible = new ArrayList<>();
        LocalDate today = LocalDate.now(IST_ZONE);
        for (Chicken hen : allFemales) {
            int minAge = farmLifecycleRulesService.getMinimumPairingAgeDays(hen.getFarmId());
            if (hen.getDateOfBirth() != null) {
                long ageDays = java.time.temporal.ChronoUnit.DAYS.between(hen.getDateOfBirth(), today);
                if (ageDays < minAge) {
                    continue;
                }
            }
            HenLifecycleStage stage = deriveLifecycleStage(hen);
            if (stage != null && stage != hen.getLifecycleStage()) {
                hen.setLifecycleStage(stage);
                chickenRepository.save(hen);
            }
            if (stage == HenLifecycleStage.AVAILABLE_FOR_PAIRING) {
                eligible.add(hen);
            }
        }
        return eligible;
    }
}
