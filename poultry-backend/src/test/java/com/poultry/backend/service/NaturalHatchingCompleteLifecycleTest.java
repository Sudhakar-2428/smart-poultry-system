package com.poultry.backend.service;

import com.poultry.backend.dto.EggCollectionDTOs.EligibleHenResponse;
import com.poultry.backend.dto.EggCollectionQueueDTOs.EggQueueSummaryResponse;
import com.poultry.backend.dto.IncubatorResponse;
import com.poultry.backend.dto.NaturalHatchingDTOs.CompleteHatchingRequest;
import com.poultry.backend.dto.NaturalHatchingDTOs.StartNaturalHatchingRequest;
import com.poultry.backend.entity.*;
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

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class NaturalHatchingCompleteLifecycleTest {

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
                .name("Alpha Rooster")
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

        // Record 4 undamaged eggs for Hen 2
        for (int i = 0; i < 4; i++) {
            eggRecordRepository.save(EggRecord.builder()
                    .hen(hen2)
                    .recordDate(LocalDate.now(IST).minusDays(5 - i))
                    .numberOfEggs(1)
                    .damagedEggs(0)
                    .remarks("Egg " + (i + 1))
                    .build());
        }
    }

    @Test
    @DisplayName("TEST 1: Hen has 8+ undamaged eggs -> Assert natural hatching recommendation is shown")
    void test1_HenWith8PlusEggsShowsRecommendation() {
        List<EligibleHenResponse> eligibleHens = eggCollectionService.getEligibleLayingHens();

        EligibleHenResponse hen1Response = eligibleHens.stream()
                .filter(h -> h.getHenId().equals(hen1.getId()))
                .findFirst().orElse(null);

        assertThat(hen1Response).isNotNull();
        assertThat(hen1Response.getNaturalHatchingRecommended()).isTrue();
        assertThat(hen1Response.getUndamagedEggCount()).isEqualTo(9);
        assertThat(hen1Response.getLifecycleState()).isEqualTo("ACTIVE_EGG_COLLECTION");

        EligibleHenResponse hen2Response = eligibleHens.stream()
                .filter(h -> h.getHenId().equals(hen2.getId()))
                .findFirst().orElse(null);

        assertThat(hen2Response).isNotNull();
        assertThat(hen2Response.getNaturalHatchingRecommended()).isFalse();
        assertThat(hen2Response.getUndamagedEggCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("TEST 2: User starts Natural Hatching -> Assert hatching batch is created")
    void test2_UserStartsNaturalHatching() {
        IncubatorResponse response = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .notes("Testing natural hatching setup")
                .build());

        assertThat(response).isNotNull();
        assertThat(response.getSourceHenId()).isEqualTo(hen1.getId());
        assertThat(response.getEggsKeptForHatching()).isEqualTo(8);
        assertThat(response.getStatus()).isEqualTo(IncubatorStatus.ACTIVE);
    }

    @Test
    @DisplayName("TEST 3: Immediately after hatching creation -> Assert hen is NOT in active Egg Collection")
    void test3_ImmediatelyAfterHatchingCreation() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        Chicken updatedHen1 = chickenRepository.findById(hen1.getId()).orElseThrow();
        assertThat(updatedHen1.getStatus()).isEqualTo(ChickenStatus.BROODER);

        assertThat(eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(LocalDate.now(IST), hen1.getId())).isEmpty();

        List<EggCollection> collections = eggCollectionRepository.findAll();
        assertThat(collections).anyMatch(c -> c.getFemaleChicken().getId().equals(hen1.getId()) &&
                (c.getStatus() == EggCollectionStatus.TRANSFERRED || c.getStatus() == EggCollectionStatus.COMPLETED));
    }

    @Test
    @DisplayName("TEST 4: Next day queue regeneration -> Assert hen does NOT return to Egg Collection")
    void test4_NextDayQueueRegeneration() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        EggQueueSummaryResponse summary = eggCollectionQueueService.generateTodayQueue();

        assertThat(summary.getItems()).noneMatch(item -> item.getChickenId().equals(hen1.getId()));
        assertThat(summary.getItems()).anyMatch(item -> item.getChickenId().equals(hen2.getId()));
    }

    @Test
    @DisplayName("TEST 5: Immediately after starting hatching -> Assert hen is removed from active Egg Collection")
    void test5_ImmediatelyAfterHatchingStarts() {
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        List<EligibleHenResponse> eligibleHens = eggCollectionService.getEligibleLayingHens();
        assertThat(eligibleHens).noneMatch(h -> h.getHenId().equals(hen1.getId()));
    }

    @Test
    @DisplayName("TEST 6: After 2 days -> Assert hen is removed completely from active Egg Collection page")
    void test6_After2DayTransition() {
        IncubatorResponse batch = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        // Simulate 3 days later
        IncubatorBatch entity = incubatorBatchRepository.findById(batch.getId()).orElseThrow();
        entity.setStartDate(LocalDate.now(IST).minusDays(3));
        incubatorBatchRepository.save(entity);

        List<EligibleHenResponse> eligibleHens = eggCollectionService.getEligibleLayingHens();
        assertThat(eligibleHens).noneMatch(h -> h.getHenId().equals(hen1.getId()));
    }

    @Test
    @DisplayName("TEST 7: During hatching -> Assert hen exists in Active Hatching")
    void test7_DuringHatchingInActiveHatching() {
        IncubatorResponse batch = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        List<IncubatorBatch> activeBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .toList();

        assertThat(activeBatches).anyMatch(b -> b.getId().equals(batch.getId()));
    }

    @Test
    @DisplayName("TEST 8: After manual hatching completion -> Assert hen is removed from Active Hatching")
    void test8_AfterManualHatchingCompletion() {
        IncubatorResponse batch = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        hatchingService.completeHatching(batch.getId(), CompleteHatchingRequest.builder().reason("Manual test complete").build(), "Worker");

        IncubatorBatch completedEntity = incubatorBatchRepository.findById(batch.getId()).orElseThrow();
        assertThat(completedEntity.getStatus()).isEqualTo(IncubatorStatus.COMPLETED);

        Chicken releasedHen = chickenRepository.findById(hen1.getId()).orElseThrow();
        assertThat(releasedHen.getStatus()).isEqualTo(ChickenStatus.ACTIVE);
    }

    @Test
    @DisplayName("TEST 9: After automatic 25-day completion -> Assert hen is removed from Active Hatching")
    void test9_AfterAutomatic25DayCompletion() {
        IncubatorResponse batch = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        IncubatorBatch entity = incubatorBatchRepository.findById(batch.getId()).orElseThrow();
        entity.setStartDate(LocalDate.now(IST).minusDays(26));
        incubatorBatchRepository.save(entity);

        hatchingService.checkAndAutoCompleteOverdueBatches();

        IncubatorBatch autoCompletedEntity = incubatorBatchRepository.findById(batch.getId()).orElseThrow();
        assertThat(autoCompletedEntity.getStatus()).isEqualTo(IncubatorStatus.COMPLETED);

        Chicken releasedHen = chickenRepository.findById(hen1.getId()).orElseThrow();
        assertThat(releasedHen.getStatus()).isEqualTo(ChickenStatus.ACTIVE);
    }

    @Test
    @DisplayName("TEST 10: Assert all historical records remain intact")
    void test10_HistoricalRecordsIntact() {
        long hen1EggCountBefore = eggRecordRepository.sumTotalEggsByHenId(hen1.getId());
        assertThat(hen1EggCountBefore).isEqualTo(9);

        IncubatorResponse batch = hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen1.getId())
                .eggsKeptForHatching(8)
                .build());

        hatchingService.completeHatching(batch.getId(), CompleteHatchingRequest.builder().reason("Historical check").build(), "Worker");

        long hen1EggCountAfter = eggRecordRepository.sumTotalEggsByHenId(hen1.getId());
        assertThat(hen1EggCountAfter).isEqualTo(9);

        List<EggRecord> records = eggRecordRepository.findByHenId(hen1.getId());
        assertThat(records).hasSize(9);
        assertThat(incubatorBatchRepository.findById(batch.getId())).isPresent();
    }
}
