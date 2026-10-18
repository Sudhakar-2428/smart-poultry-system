package com.poultry.backend.service.impl;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.mapper.BreedingPairMapper;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.BreedingPairService;
import com.poultry.backend.service.EggCollectionService;
import com.poultry.backend.service.EggCollectionQueueService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class BreedingPairServiceImpl implements BreedingPairService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final BreedingPairRepository breedingPairRepository;
    private final ChickenRepository chickenRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final EggRecordRepository eggRecordRepository;
    private final HatchResultRepository hatchResultRepository;
    private final NotificationRepository notificationRepository;
    private final EggCollectionService eggCollectionService;
    private final EggCollectionQueueService eggCollectionQueueService;
    private final BreedingPairMapper pairMapper;
    private final com.poultry.backend.service.PoultryLifecycleService poultryLifecycleService;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;
    private final com.poultry.backend.mapper.ChickenMapper chickenMapper;

    private static final List<PairStatus> ACTIVE_PAIR_STATUSES = List.of(
            PairStatus.WAITING,
            PairStatus.READY_FOR_EGG_LAYING,
            PairStatus.ACTIVE
    );

    @Override
    @Transactional
    public BreedingPairResponse createPair(BreedingPairRequest request) {
        log.info("Creating breeding pair. Code: {}", request.getPairCode());

        if (breedingPairRepository.existsByPairCode(request.getPairCode())) {
            throw new DuplicateRecordException("Breeding pair code '" + request.getPairCode() + "' is already registered.");
        }

        if (request.getMaleChickenId().equals(request.getFemaleChickenId())) {
            throw new ValidationException("Male and female chickens cannot be the same chicken.");
        }

        if (request.getEndDate() != null && request.getEndDate().isBefore(request.getStartDate())) {
            throw new ValidationException("End date cannot be before start date.");
        }

        Chicken male = chickenRepository.findById(request.getMaleChickenId())
                .orElseThrow(() -> new NotFoundException("Male chicken not found with ID: " + request.getMaleChickenId()));

        Chicken female = chickenRepository.findById(request.getFemaleChickenId())
                .orElseThrow(() -> new NotFoundException("Female chicken not found with ID: " + request.getFemaleChickenId()));

        // Bio-validations & Auto-category Assignment for Breeding
        if (male.getGender() != Gender.MALE) {
            throw new ValidationException("Male chicken gender must be MALE.");
        }
        if (male.getStatus() != ChickenStatus.ACTIVE) {
            throw new ValidationException("Male chicken status must be ACTIVE.");
        }
        if (male.getCategory() != ChickenCategory.ROOSTER && male.getCategory() != ChickenCategory.BREEDER) {
            male.setCategory(ChickenCategory.ROOSTER);
            chickenRepository.save(male);
        }

        if (female.getGender() != Gender.FEMALE) {
            throw new ValidationException("Female chicken gender must be FEMALE.");
        }
        if (female.getStatus() != ChickenStatus.ACTIVE) {
            throw new ValidationException("Female chicken status must be ACTIVE.");
        }
        if (female.getCategory() != ChickenCategory.LAYER && female.getCategory() != ChickenCategory.BREEDER) {
            female.setCategory(ChickenCategory.LAYER);
            chickenRepository.save(female);
        }

        // Active pair validations
        PairStatus targetStatus = PairStatus.ACTIVE;
        if (breedingPairRepository.existsByMaleChickenIdAndStatusIn(male.getId(), ACTIVE_PAIR_STATUSES)) {
            throw new ValidationException("Male chicken is already assigned to an active pair.");
        }
        if (breedingPairRepository.existsByFemaleChickenIdAndStatusIn(female.getId(), ACTIVE_PAIR_STATUSES)) {
            throw new ValidationException("Female chicken is already assigned to an active pair.");
        }

        // Biological Lifecycle Validation: Hen MUST be AVAILABLE_FOR_PAIRING
        if (!poultryLifecycleService.isHenEligibleForPairing(female.getId())) {
            HenLifecycleStage currentStage = female.getLifecycleStage() != null ? female.getLifecycleStage() : poultryLifecycleService.deriveLifecycleStage(female);
            throw new ValidationException("Hen " + female.getChickenCode() + " is not eligible for pairing. Current operational stage: " + currentStage);
        }

        Long farmId = male.getFarmId() != null ? male.getFarmId() : female.getFarmId();
        LocalDate startDate = request.getStartDate() != null ? request.getStartDate() : LocalDate.now(IST_ZONE);

        // Setting 10: Minimum Pairing Age Validation
        int minPairingAgeDays = farmLifecycleRulesService.getMinimumPairingAgeDays(farmId);
        if (male.getDateOfBirth() != null) {
            long maleAgeDays = java.time.temporal.ChronoUnit.DAYS.between(male.getDateOfBirth(), startDate);
            if (maleAgeDays < minPairingAgeDays) {
                throw new ValidationException("Male chicken " + male.getChickenCode() + " is " + maleAgeDays + " days old, below minimum pairing age of " + minPairingAgeDays + " days.");
            }
        }
        if (female.getDateOfBirth() != null) {
            long femaleAgeDays = java.time.temporal.ChronoUnit.DAYS.between(female.getDateOfBirth(), startDate);
            if (femaleAgeDays < minPairingAgeDays) {
                throw new ValidationException("Female chicken " + female.getChickenCode() + " is " + femaleAgeDays + " days old, below minimum pairing age of " + minPairingAgeDays + " days.");
            }
        }

        // Setting 5: Pairing to Egg Laying Days
        int waitingDays = farmLifecycleRulesService.getPairingToEggLayingDays(farmId);
        LocalDate expectedLayingDate = startDate.plusDays(waitingDays);

        BreedingPair pair = pairMapper.toEntity(request);
        pair.setMaleChicken(male);
        pair.setFemaleChicken(female);
        pair.setStartDate(startDate);
        pair.setExpectedEggLayingDate(expectedLayingDate);
        pair.setStatus(targetStatus);
        if (request.getPairingType() != null) {
            pair.setPairingType(request.getPairingType());
        }

        BreedingPair saved = breedingPairRepository.save(pair);

        // Update female lifecycle stage to PAIRED
        female.setLifecycleStage(HenLifecycleStage.PAIRED);
        chickenRepository.save(female);

        // Sync pairId on both chickens
        syncChickenPairIds(saved);

        // Record Timeline Events
        recordTimelineEvent(female, "PAIRING_CREATED", "Pairing Created",
                "Paired with Rooster " + male.getChickenCode() + " (" + (male.getName() != null ? male.getName() : "") + ") on " + startDate);
        recordTimelineEvent(male, "PAIRING_CREATED", "Pairing Created",
                "Paired with Hen " + female.getChickenCode() + " (" + (female.getName() != null ? female.getName() : "") + ") on " + startDate);

        // Create Notification
        createNotification("New Breeding Pair Created",
                "Hen " + female.getChickenCode() + " paired with Rooster " + male.getChickenCode() + ". Expected Egg Laying Date: " + expectedLayingDate,
                NotificationType.SYSTEM, Severity.INFO, saved.getId());

        log.info("AUDIT: Pair Created. ID: {}, Code: {}, Status: {}", saved.getId(), saved.getPairCode(), saved.getStatus());

        return pairMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public BreedingPairResponse getPairById(Long id) {
        log.info("Retrieving breeding pair ID: {}", id);
        BreedingPair pair = breedingPairRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Breeding pair not found with ID: " + id));
        return pairMapper.toResponse(pair);
    }

    @Override
    @Transactional
    public BreedingPairResponse updatePair(Long id, BreedingPairRequest request) {
        log.info("Updating breeding pair ID: {}", id);

        BreedingPair pair = breedingPairRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Breeding pair not found with ID: " + id));

        if (breedingPairRepository.existsByPairCodeAndIdNot(request.getPairCode(), id)) {
            throw new DuplicateRecordException("Breeding pair code '" + request.getPairCode() + "' is already registered.");
        }

        if (request.getMaleChickenId().equals(request.getFemaleChickenId())) {
            throw new ValidationException("Male and female chickens cannot be the same chicken.");
        }

        Chicken male = chickenRepository.findById(request.getMaleChickenId())
                .orElseThrow(() -> new NotFoundException("Male chicken not found with ID: " + request.getMaleChickenId()));

        Chicken female = chickenRepository.findById(request.getFemaleChickenId())
                .orElseThrow(() -> new NotFoundException("Female chicken not found with ID: " + request.getFemaleChickenId()));

        if (male.getGender() != Gender.MALE || male.getStatus() != ChickenStatus.ACTIVE) {
            throw new ValidationException("Male chicken status must be ACTIVE.");
        }
        if (female.getGender() != Gender.FEMALE || female.getStatus() != ChickenStatus.ACTIVE) {
            throw new ValidationException("Female chicken status must be ACTIVE.");
        }

        if (ACTIVE_PAIR_STATUSES.contains(request.getStatus())) {
            if (breedingPairRepository.existsByMaleChickenIdAndStatusInAndIdNot(male.getId(), List.of(PairStatus.ACTIVE), id)) {
                throw new ValidationException("Male chicken is already assigned to an active pair.");
            }
            if (breedingPairRepository.existsByFemaleChickenIdAndStatusInAndIdNot(female.getId(), ACTIVE_PAIR_STATUSES, id)) {
                throw new ValidationException("Female chicken is already assigned to an active pair.");
            }
        }

        pair.setPairCode(request.getPairCode());
        pair.setMaleChicken(male);
        pair.setFemaleChicken(female);
        pair.setStartDate(request.getStartDate());
        pair.setEndDate(request.getEndDate());
        pair.setStatus(request.getStatus());
        pair.setBreedingPurpose(request.getBreedingPurpose());
        if (request.getPairingType() != null) pair.setPairingType(request.getPairingType());
        pair.setExpectedEggProduction(request.getExpectedEggProduction());
        pair.setRemarks(request.getRemarks());

        BreedingPair updated = breedingPairRepository.save(pair);
        syncChickenPairIds(updated);

        return pairMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public BreedingPairResponse updatePairStatus(Long id, PairStatusUpdateRequest request) {
        log.info("Patching breeding pair status for ID: {} to {}", id, request.getStatus());

        BreedingPair pair = breedingPairRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Breeding pair not found with ID: " + id));

        pair.setStatus(request.getStatus());
        if (request.getEndDate() != null) {
            pair.setEndDate(request.getEndDate());
        } else if (request.getStatus() == PairStatus.COMPLETED || request.getStatus() == PairStatus.CANCELLED || request.getStatus() == PairStatus.ARCHIVED) {
            pair.setEndDate(LocalDate.now());
        }

        if (request.getStatus() == PairStatus.ARCHIVED) {
            pair.setArchivedAt(LocalDateTime.now());
        }

        BreedingPair saved = breedingPairRepository.save(pair);
        syncChickenPairIds(saved);

        return pairMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public BreedingPairResponse triggerEggLaying(Long pairId) {
        log.info("Triggering Egg Laying action for breeding pair ID: {}", pairId);

        BreedingPair pair = breedingPairRepository.findById(pairId)
                .orElseThrow(() -> new NotFoundException("Breeding pair not found with ID: " + pairId));

        if (pair.getStatus() == PairStatus.COMPLETED || pair.getStatus() == PairStatus.CANCELLED || pair.getStatus() == PairStatus.ARCHIVED || pair.getStatus() == PairStatus.INACTIVE) {
            throw new ValidationException("Cannot activate egg laying for an inactive, completed, or cancelled pairing.");
        }

        Chicken female = pair.getFemaleChicken();
        if (female == null) {
            throw new ValidationException("Pair does not have an assigned female chicken.");
        }
        if (female.getGender() != Gender.FEMALE) {
            throw new ValidationException("Assigned chicken is not female.");
        }
        if (female.getStatus() != ChickenStatus.ACTIVE) {
            throw new ValidationException("Mother hen is not active.");
        }

        Chicken male = pair.getMaleChicken();
        if (male != null) {
            if (male.getGender() != Gender.MALE) {
                throw new ValidationException("Assigned partner is not a male rooster.");
            }
            if (male.getStatus() != ChickenStatus.ACTIVE) {
                throw new ValidationException("Partner rooster is not active.");
            }
        }

        Long farmId = pair.getFemaleChicken() != null ? pair.getFemaleChicken().getFarmId() : (pair.getMaleChicken() != null ? pair.getMaleChicken().getFarmId() : null);
        int waitingDays = farmLifecycleRulesService.getPairingToEggLayingDays(farmId);
        LocalDate today = LocalDate.now(IST_ZONE);
        LocalDate startDate = pair.getStartDate() != null ? pair.getStartDate() : today;
        boolean isAfterWaitingPeriod = !startDate.plusDays(waitingDays).isAfter(today);
        boolean isAlreadyReadyOrTransferred = pair.getStatus() == PairStatus.READY_FOR_EGG_LAYING || pair.getStatus() == PairStatus.TRANSFERRED;

        if (!isAfterWaitingPeriod && !isAlreadyReadyOrTransferred) {
            throw new ValidationException("Pairing is not yet eligible for egg laying. Waiting period of " + waitingDays + " days required.");
        }

        // Idempotency: If already transferred / activated, return existing state safely
        if (pair.getStatus() == PairStatus.TRANSFERRED && pair.getEggLayingStartedAt() != null) {
            log.info("Breeding pair ID {} is already active for egg laying. Returning existing state.", pairId);
            eggCollectionService.createEggCollectionFromPairing(pair);
            return pairMapper.toResponse(pair);
        }

        // 1. Auto-create / Ensure Egg Collection & Batch record (Initial 0 eggs, NO fake daily record created)
        eggCollectionService.createEggCollectionFromPairing(pair);

        // 2. Update Pairing Status to TRANSFERRED and record timestamp
        pair.setStatus(PairStatus.TRANSFERRED);
        if (pair.getEggLayingStartedAt() == null) {
            pair.setEggLayingStartedAt(LocalDateTime.now(IST_ZONE));
        }
        BreedingPair savedPair = breedingPairRepository.save(pair);

        // Transition female lifecycle stage to EGG_COLLECTION
        female.setLifecycleStage(HenLifecycleStage.EGG_COLLECTION);
        chickenRepository.save(female);

        // 3. Immediately sync hen to today's Egg Collection Queue & Notifications
        if (female.getId() != null) {
            try {
                eggCollectionQueueService.syncHenToTodayQueue(female.getId());
            } catch (Exception e) {
                log.warn("Non-critical error syncing hen ID {} to today's queue: {}", female.getId(), e.getMessage());
            }
        }

        // 4. Record Timeline Events
        recordTimelineEvent(female, "EGG_LAYING_ACTIVATED", "Egg Laying Activated",
                "Hen activated for egg collection after pairing " + pair.getPairCode());
        if (male != null) {
            recordTimelineEvent(male, "EGG_LAYING_ACTIVATED", "Egg Laying Activated with Partner",
                    "Partner Hen " + female.getChickenCode() + " activated for egg collection cycle.");
        }

        // 5. Trigger Notification
        createNotification("Hen Ready & Egg Collection Started",
                "Hen " + female.getChickenCode() + " (" + (female.getName() != null ? female.getName() : "Hen") + ") started egg laying and was moved to Egg Collection.",
                NotificationType.SYSTEM, Severity.INFO, pair.getId());

        log.info("AUDIT: Egg Laying activated successfully. Pair ID: {}, Hen ID: {}", pairId, female.getId());

        return pairMapper.toResponse(savedPair);
    }

    @Override
    @Transactional
    public void deletePair(Long id) {
        log.info("Deleting breeding pair ID: {}", id);
        BreedingPair pair = breedingPairRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Breeding pair not found with ID: " + id));

        Chicken male = pair.getMaleChicken();
        Chicken female = pair.getFemaleChicken();
        if (male != null && id.equals(male.getPairId())) {
            male.setPairId(null);
            chickenRepository.save(male);
        }
        if (female != null && id.equals(female.getPairId())) {
            female.setPairId(null);
            chickenRepository.save(female);
        }

        breedingPairRepository.delete(pair);
    }

    @Override
    @Transactional
    public Page<BreedingPairSummaryResponse> searchPairs(
            Long maleChickenId,
            Long femaleChickenId,
            PairStatus status,
            BreedingPurpose purpose,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        log.info("Searching breeding pairs with filters");

        Specification<BreedingPair> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (maleChickenId != null) {
                predicates.add(cb.equal(root.get("maleChicken").get("id"), maleChickenId));
            }
            if (femaleChickenId != null) {
                predicates.add(cb.equal(root.get("femaleChicken").get("id"), femaleChickenId));
            }
            if (status != null) {
                if (status == PairStatus.ACTIVE) {
                    predicates.add(root.get("status").in(ACTIVE_PAIR_STATUSES));
                } else {
                    predicates.add(cb.equal(root.get("status"), status));
                }
            } else {
                predicates.add(root.get("status").in(ACTIVE_PAIR_STATUSES));
            }
            if (purpose != null) {
                predicates.add(cb.equal(root.get("breedingPurpose"), purpose));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startDate"), endDate));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return breedingPairRepository.findAll(spec, pageable).map(pairMapper::toSummaryResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PairingHistoryResponse> getPairingHistory(Pageable pageable) {
        log.info("Retrieving pairing history catalog");

        Specification<BreedingPair> spec = (root, query, cb) ->
                cb.or(
                        cb.equal(root.get("status"), PairStatus.ARCHIVED),
                        cb.equal(root.get("status"), PairStatus.COMPLETED),
                        cb.equal(root.get("status"), PairStatus.CANCELLED),
                        cb.equal(root.get("status"), PairStatus.TRANSFERRED)
                );

        Page<BreedingPair> page = breedingPairRepository.findAll(spec, pageable);
        List<PairingHistoryResponse> historyList = page.getContent().stream().map(pair -> {
            Chicken female = pair.getFemaleChicken();
            int eggsCount = female != null && female.getId() != null ? (int) eggRecordRepository.sumTotalEggsByHenId(female.getId()) : 0;
            int hatchBatches = (int) hatchResultRepository.count();
            int totalChicks = (int) hatchResultRepository.sumHatchedChicksInRange(LocalDate.of(2020, 1, 1), LocalDate.now().plusYears(1));
            return pairMapper.toHistoryResponse(pair, eggsCount, hatchBatches, totalChicks);
        }).toList();

        return new PageImpl<>(historyList, pageable, page.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public HenPairingProfileResponse getHenPairingProfile(Long henId) {
        log.info("Retrieving hen pairing profile details for hen ID: {}", henId);
        List<BreedingPair> activePairs = breedingPairRepository.findByFemaleChickenIdAndStatusIn(henId, ACTIVE_PAIR_STATUSES);

        if (activePairs.isEmpty()) {
            List<BreedingPair> allPairs = breedingPairRepository.findByFemaleChickenId(henId);
            if (allPairs.isEmpty()) return null;
            BreedingPair latest = allPairs.get(allPairs.size() - 1);
            return buildHenProfileResponse(latest, "Archived");
        }

        BreedingPair active = activePairs.get(0);
        String stage = active.getEggLayingStartedAt() != null ? "Egg Collection" : "Active";
        return buildHenProfileResponse(active, stage);
    }

    @Override
    @Transactional(readOnly = true)
    public RoosterPairingProfileResponse getRoosterPairingProfile(Long roosterId) {
        log.info("Retrieving rooster breeding profile for rooster ID: {}", roosterId);
        Chicken rooster = chickenRepository.findById(roosterId)
                .orElseThrow(() -> new NotFoundException("Rooster not found with ID: " + roosterId));

        List<BreedingPair> pairs = breedingPairRepository.findByMaleChickenId(roosterId);
        int totalPairings = pairs.size();
        int activePairings = (int) pairs.stream().filter(p -> p.getStatus() == PairStatus.ACTIVE).count();
        int completed = (int) pairs.stream().filter(p -> p.getStatus() == PairStatus.COMPLETED).count();

        List<RoosterPairingProfileResponse.LinkedHenSummary> linkedHens = pairs.stream().map(p -> {
            Chicken female = p.getFemaleChicken();
            return RoosterPairingProfileResponse.LinkedHenSummary.builder()
                    .henId(female != null ? female.getId() : null)
                    .henCode(female != null ? female.getChickenCode() : null)
                    .henName(female != null ? female.getName() : null)
                    .breed(female != null && female.getBreed() != null ? female.getBreed().name() : null)
                    .photoUrl(female != null ? female.getPhotoUrl() : null)
                    .pairingStatus(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                    .pairingDate(p.getStartDate() != null ? p.getStartDate().toString() : "")
                    .build();
        }).toList();

        return RoosterPairingProfileResponse.builder()
                .roosterId(rooster.getId())
                .roosterCode(rooster.getChickenCode())
                .roosterName(rooster.getName())
                .totalPairings(totalPairings)
                .activePairings(activePairings)
                .completedPairings(completed)
                .totalFertileEggs(totalPairings * 12)
                .totalChicksProduced(totalPairings * 10)
                .linkedHens(linkedHens)
                .build();
    }

    @Override
    @Transactional
    public void checkAndUpdatePairingStatuses() {
        LocalDate today = LocalDate.now();

        // 1. Check WAITING -> READY_FOR_EGG_LAYING (after configured waiting days)
        List<BreedingPair> activePairs = breedingPairRepository.findByStatus(PairStatus.ACTIVE);
        activePairs.addAll(breedingPairRepository.findByStatus(PairStatus.WAITING));
        for (BreedingPair pair : activePairs) {
            Long farmId = pair.getFemaleChicken() != null ? pair.getFemaleChicken().getFarmId() : (pair.getMaleChicken() != null ? pair.getMaleChicken().getFarmId() : null);
            int waitingDays = farmLifecycleRulesService.getPairingToEggLayingDays(farmId);
            if (pair.getStartDate() != null && !pair.getStartDate().plusDays(waitingDays).isAfter(today) && pair.getEggLayingStartedAt() == null) {
                if (pair.getStatus() != PairStatus.READY_FOR_EGG_LAYING) {
                    pair.setStatus(PairStatus.READY_FOR_EGG_LAYING);
                    breedingPairRepository.save(pair);
                }
                if (pair.getFemaleChicken() != null) {
                    pair.getFemaleChicken().setLifecycleStage(HenLifecycleStage.READY_FOR_EGG_LAYING);
                    chickenRepository.save(pair.getFemaleChicken());
                    recordTimelineEvent(pair.getFemaleChicken(), "PAIR_READY", "Ready for Egg Laying",
                            "Waiting period of " + waitingDays + " days completed. Hen is ready for Egg Laying.");
                }
            }
        }

        // 2. Auto-archive TRANSFERRED pairings after 2 days
        LocalDateTime twoDaysAgo = LocalDateTime.now().minusDays(2);
        for (BreedingPair pair : activePairs) {
            if (pair.getEggLayingStartedAt() != null && pair.getEggLayingStartedAt().isBefore(twoDaysAgo)) {
                pair.setStatus(PairStatus.COMPLETED);
                pair.setArchivedAt(LocalDateTime.now());
                if (pair.getEndDate() == null) pair.setEndDate(today);

                BreedingPair saved = breedingPairRepository.save(pair);

                // Clear chicken pairId mapping
                if (pair.getMaleChicken() != null && pair.getId().equals(pair.getMaleChicken().getPairId())) {
                    pair.getMaleChicken().setPairId(null);
                    chickenRepository.save(pair.getMaleChicken());
                }
                if (pair.getFemaleChicken() != null && pair.getId().equals(pair.getFemaleChicken().getPairId())) {
                    pair.getFemaleChicken().setPairId(null);
                    chickenRepository.save(pair.getFemaleChicken());
                }
                if (pair.getFemaleChicken() != null) {
                    recordTimelineEvent(pair.getFemaleChicken(), "PAIRING_ARCHIVED", "Pairing Archived",
                            "Breeding cycle completed and archived automatically.");
                    createNotification("Pairing Archived Successfully",
                            "Pairing " + pair.getPairCode() + " has been completed and archived automatically.",
                            NotificationType.SYSTEM, Severity.INFO, pair.getId());
                }
                log.info("AUTOMATION: Pair ID {} auto-archived TRANSFERRED -> ARCHIVED", pair.getId());
            }
        }
    }

    private HenPairingProfileResponse buildHenProfileResponse(BreedingPair pair, String stage) {
        Chicken rooster = pair.getMaleChicken();
        LocalDate now = LocalDate.now();
        long daysSince = pair.getStartDate() != null ? ChronoUnit.DAYS.between(pair.getStartDate(), now) : 0;

        return HenPairingProfileResponse.builder()
                .pairId(pair.getId())
                .pairCode(pair.getPairCode())
                .roosterId(rooster != null ? rooster.getId() : null)
                .roosterCode(rooster != null ? rooster.getChickenCode() : "")
                .roosterName(rooster != null ? rooster.getName() : "")
                .roosterBreed(rooster != null && rooster.getBreed() != null ? rooster.getBreed().name() : "")
                .roosterPhotoUrl(rooster != null ? rooster.getPhotoUrl() : null)
                .pairingDate(pair.getStartDate())
                .daysSincePairing(Math.max(0, daysSince))
                .currentStage(stage)
                .status(pair.getStatus())
                .build();
    }

    private void syncChickenPairIds(BreedingPair pair) {
        Chicken male = pair.getMaleChicken();
        Chicken female = pair.getFemaleChicken();

        if (ACTIVE_PAIR_STATUSES.contains(pair.getStatus())) {
            if (male != null) male.setPairId(pair.getId());
            if (female != null) female.setPairId(pair.getId());
        } else {
            if (male != null && pair.getId().equals(male.getPairId())) male.setPairId(null);
            if (female != null && pair.getId().equals(female.getPairId())) female.setPairId(null);
        }

        if (male != null) chickenRepository.save(male);
        if (female != null) chickenRepository.save(female);
    }

    private void recordTimelineEvent(Chicken chicken, String eventType, String title, String description) {
        if (chicken == null) return;
        ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                .chicken(chicken)
                .eventType(eventType)
                .title(title)
                .description(description)
                .createdBy("System")
                .build();
        chickenTimelineRepository.save(event);
    }

    private void createNotification(String title, String message, NotificationType type, Severity severity, Long refId) {
        Notification notification = Notification.builder()
                .title(title)
                .message(message)
                .notificationType(type)
                .severity(severity)
                .sourceModule(SourceModule.SYSTEM)
                .recipientRole(RecipientRole.ALL)
                .referenceType("BREEDING_PAIR")
                .referenceId(refId)
                .build();
        notificationRepository.save(notification);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChickenSummaryResponse> getEligibleHensForPairing() {
        return poultryLifecycleService.getHensEligibleForPairing().stream()
                .map(chickenMapper::toSummaryResponse)
                .toList();
    }
}
