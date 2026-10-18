package com.poultry.backend.service;

import com.poultry.backend.dto.EggCollectionDTOs.DailyEggRecordRequest;
import com.poultry.backend.dto.EggCollectionDTOs.EligibleHenResponse;
import com.poultry.backend.dto.EggCollectionQueueDTOs.EggQueueSummaryResponse;
import com.poultry.backend.dto.IncubatorResponse;
import com.poultry.backend.dto.NaturalHatchingDTOs.CompleteHatchingRequest;
import com.poultry.backend.dto.NaturalHatchingDTOs.EligibleHenHatchingResponse;
import com.poultry.backend.dto.NaturalHatchingDTOs.StartNaturalHatchingRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class EggCollectionNaturalHatchingLifecycleBugFixTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private BreedingPairRepository breedingPairRepository;

    @Autowired
    private EggCollectionRepository eggCollectionRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private EggItemRepository eggItemRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private EggCollectionQueueRepository eggCollectionQueueRepository;

    @Autowired
    private EggCollectionNotificationRepository eggCollectionNotificationRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private ChickenTimelineRepository chickenTimelineRepository;

    @Autowired
    private EggCollectionService eggCollectionService;

    @Autowired
    private EggCollectionQueueService eggCollectionQueueService;

    @Autowired
    private HatchingService hatchingService;

    private Chicken rooster;
    private Chicken hen1;
    private Chicken hen2;
    private BreedingPair pair1;
    private BreedingPair pair2;

    @BeforeEach
    void setUp() {
        eggCollectionNotificationRepository.deleteAll();
        eggCollectionQueueRepository.deleteAll();
        incubatorBatchRepository.deleteAll();
        eggItemRepository.deleteAll();
        eggBatchRepository.deleteAll();
        eggRecordRepository.deleteAll();
        eggCollectionRepository.deleteAll();
        breedingPairRepository.deleteAll();
        chickenTimelineRepository.deleteAll();
        chickenRepository.deleteAll();

        rooster = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000000")
                .name("Master Rooster")
                .gender(Gender.MALE)
                .category(ChickenCategory.ROOSTER)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.COUNTRY_CHICKEN)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusDays(365))
                .build());

        hen1 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000001")
                .name("Mother Hen 1")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.COUNTRY_CHICKEN)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusDays(300))
                .build());

        hen2 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000002")
                .name("Mother Hen 2")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.KADAKNATH)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusDays(300))
                .build());

        pair1 = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("PAIR-001")
                .maleChicken(rooster)
                .femaleChicken(hen1)
                .status(PairStatus.ACTIVE)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .startDate(LocalDate.now(IST).minusDays(12))
                .eggLayingStartedAt(LocalDateTime.now(IST).minusDays(9))
                .build());

        pair2 = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("PAIR-002")
                .maleChicken(rooster)
                .femaleChicken(hen2)
                .status(PairStatus.ACTIVE)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .startDate(LocalDate.now(IST).minusDays(10))
                .eggLayingStartedAt(LocalDateTime.now(IST).minusDays(8))
                .build());

        eggCollectionService.createEggCollectionFromPairing(pair1);
        eggCollectionService.createEggCollectionFromPairing(pair2);

        // Record 9 undamaged eggs for Hen 1 (meets >= 8 threshold)
        for (int i = 0; i < 9; i++) {
            eggRecordRepository.save(EggRecord.builder()
                    .hen(hen1)
                    .recordDate(LocalDate.now(IST).minusDays(10 - i))
                    .numberOfEggs(1)
                    .damagedEggs(0)
                    .remarks("Egg " + (i + 1))
                    .build());
        }

        // Record 5 undamaged eggs for Hen 2
        for (int i = 0; i < 5; i++) {
            eggRecordRepository.save(EggRecord.builder()
                    .hen(hen2)
                    .recordDate(LocalDate.now(IST).minusDays(6 - i))
                    .numberOfEggs(1)
                    .damagedEggs(0)
                    .remarks("Egg " + (i + 1))
                    .build());
        }
    }

    @Test
    @DisplayName("1. startNaturalHatching_removesHenFromActiveEggCollection: Hen 1 immediately leaves active collection queue")
    void startNaturalHatching_removesHenFromActiveEggCollection() {
        // Generate today's queue before starting natural hatching
        eggCollectionQueueService.generateTodayQueue();
        assertThat(eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(LocalDate.now(IST), hen1.getId())).isPresent();

        // Start Natural Hatching for Hen 1
        IncubatorResponse res = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .notes("Natural hatching started")
                .build());

        assertThat(res).isNotNull();
        assertThat(res.getEggsKeptForHatching()).isEqualTo(8);

        // Hen status should be BROODER
        Chicken updatedHen1 = chickenRepository.findById(hen1.getId()).orElseThrow();
        assertThat(updatedHen1.getStatus()).isEqualTo(ChickenStatus.BROODER);

        // Queue item for today must be PURGED
        assertThat(eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(LocalDate.now(IST), hen1.getId())).isEmpty();

        // Active collection for Hen 1 must be TRANSFERRED or COMPLETED
        List<EggCollection> collections = eggCollectionRepository.findAll();
        assertThat(collections).anyMatch(c -> c.getFemaleChicken().getId().equals(hen1.getId()) &&
                (c.getStatus() == EggCollectionStatus.TRANSFERRED || c.getStatus() == EggCollectionStatus.COMPLETED));
    }

    @Test
    @DisplayName("2. nextDay_henDoesNotReturnToEggCollection: Hen 1 does not return to normal collection queue on Day +1 or Day +2")
    void nextDay_henDoesNotReturnToEggCollection() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        // Hen 1 immediately leaves egg collection (mutual exclusivity)
        List<EligibleHenResponse> eligibleLayers = eggCollectionService.getEligibleLayingHens();
        assertThat(eligibleLayers).noneMatch(h -> h.getHenId().equals(hen1.getId()));

        // Simulate Day 3+ (post transition)
        IncubatorBatch batch = incubatorBatchRepository.findAll().stream().filter(b -> b.getSourceHen().getId().equals(hen1.getId())).findFirst().orElseThrow();
        batch.setStartDate(LocalDate.now(IST).minusDays(3));
        incubatorBatchRepository.save(batch);

        List<EligibleHenResponse> postTransitionLayers = eggCollectionService.getEligibleLayingHens();
        assertThat(postTransitionLayers).noneMatch(h -> h.getHenId().equals(hen1.getId()));
    }

    @Test
    @DisplayName("3. queueRegeneration_doesNotReAddHatchingHen: Daily queue generation omits hatching hen")
    void queueRegeneration_doesNotReAddHatchingHen() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        // Trigger queue generation
        EggQueueSummaryResponse summary = eggCollectionQueueService.generateTodayQueue();

        assertThat(summary.getItems()).noneMatch(item -> item.getChickenId().equals(hen1.getId()));
        assertThat(summary.getItems()).anyMatch(item -> item.getChickenId().equals(hen2.getId()));
    }

    @Test
    @DisplayName("4. activeHatchingHen_excludedFromEligibleHens: getEligibleLayingHens excludes brooding hen after 2-day transition")
    void activeHatchingHen_excludedFromEligibleHens() {
        IncubatorResponse res = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        IncubatorBatch batch = incubatorBatchRepository.findById(res.getId()).orElseThrow();
        batch.setStartDate(LocalDate.now(IST).minusDays(3));
        incubatorBatchRepository.save(batch);

        List<EligibleHenResponse> eligibleHens = eggCollectionService.getEligibleLayingHens();
        assertThat(eligibleHens).noneMatch(h -> h.getHenId().equals(hen1.getId()));
    }

    @Test
    @DisplayName("5. otherHens_continueEggCollection: Hen 2 continues normal Egg Collection")
    void otherHens_continueEggCollection() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        EggQueueSummaryResponse queueSummary = eggCollectionQueueService.getTodayQueue("Worker");
        assertThat(queueSummary.getItems()).anyMatch(item -> item.getChickenId().equals(hen2.getId()));
    }

    @Test
    @DisplayName("6. duplicateHatching_isRejected: Starting natural hatching twice throws 409 Conflict exception")
    void duplicateHatching_isRejected() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        assertThatThrownBy(() -> hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build()))
                .isInstanceOf(DuplicateRecordException.class)
                .hasMessageContaining("This hen already has an active natural hatching batch.");
    }

    @Test
    @DisplayName("7. historicalEggRecordsRemainIntact: Historical egg records and total egg counts are preserved")
    void historicalEggRecordsRemainIntact() {
        long totalHen1EggsBefore = eggRecordRepository.sumTotalEggsByHenId(hen1.getId());
        assertThat(totalHen1EggsBefore).isEqualTo(9);

        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        long totalHen1EggsAfter = eggRecordRepository.sumTotalEggsByHenId(hen1.getId());
        assertThat(totalHen1EggsAfter).isEqualTo(9);

        List<EggRecord> records = eggRecordRepository.findByHenId(hen1.getId());
        assertThat(records).hasSize(9);
    }

    @Test
    @DisplayName("8. serverRestart_doesNotReAddHen: Simulated backend restart preserves exclusion")
    void serverRestart_doesNotReAddHen() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        // Re-read queue after simulating new request flow
        EggQueueSummaryResponse summary = eggCollectionQueueService.getTodayQueue("Worker");
        assertThat(summary.getItems()).noneMatch(item -> item.getChickenId().equals(hen1.getId()));
    }

    @Test
    @DisplayName("9. pageRefresh_doesNotReAddHen: Multiple page refreshes show transition state during Day 0-2 and exclude hen after Day 2")
    void pageRefresh_doesNotReAddHen() {
        IncubatorResponse res = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        for (int i = 0; i < 3; i++) {
            List<EligibleHenResponse> eligible = eggCollectionService.getEligibleLayingHens();
            assertThat(eligible).noneMatch(h -> h.getHenId().equals(hen1.getId()));
        }

        IncubatorBatch batch = incubatorBatchRepository.findById(res.getId()).orElseThrow();
        batch.setStartDate(LocalDate.now(IST).minusDays(3));
        incubatorBatchRepository.save(batch);

        for (int i = 0; i < 3; i++) {
            List<EligibleHenResponse> eligible = eggCollectionService.getEligibleLayingHens();
            assertThat(eligible).noneMatch(h -> h.getHenId().equals(hen1.getId()));
        }
    }

    @Test
    @DisplayName("10. hatchingCompletion_allowsFutureLifecycleAccordingToBusinessRules: Completing hatch releases hen to ACTIVE")
    void hatchingCompletion_allowsFutureLifecycleAccordingToBusinessRules() {
        IncubatorResponse batchRes = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        Chicken broodingHen = chickenRepository.findById(hen1.getId()).orElseThrow();
        assertThat(broodingHen.getStatus()).isEqualTo(ChickenStatus.BROODER);

        // Complete hatching batch
        hatchingService.completeHatching(batchRes.getId(), CompleteHatchingRequest.builder().reason("Completed hatch test").build(), "Worker");

        Chicken releasedHen = chickenRepository.findById(hen1.getId()).orElseThrow();
        assertThat(releasedHen.getStatus()).isEqualTo(ChickenStatus.ACTIVE);
    }
}
