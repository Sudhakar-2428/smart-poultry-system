package com.poultry.backend.service;

import com.poultry.backend.dto.EggCollectionDTOs.*;
import com.poultry.backend.dto.EggCollectionQueueDTOs.*;
import com.poultry.backend.dto.NaturalHatchingDTOs.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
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
public class EggTrackingWorkflowAndStopLayingIntegrationTest {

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

    private Chicken testRooster;
    private Chicken testHen1;
    private Chicken testHen2;
    private BreedingPair testPair1;
    private BreedingPair testPair2;
    private EggCollection testCollection1;
    private EggCollection testCollection2;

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

        testRooster = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000001")
                .name("Alpha Rooster")
                .gender(Gender.MALE)
                .category(ChickenCategory.ROOSTER)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.COUNTRY_CHICKEN)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusDays(360))
                .build());

        testHen1 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000002")
                .name("Laying Hen 1")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.COUNTRY_CHICKEN)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusDays(300))
                .build());

        testHen2 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000003")
                .name("Laying Hen 2")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.KADAKNATH)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusDays(300))
                .build());

        testPair1 = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("PAIR-001")
                .maleChicken(testRooster)
                .femaleChicken(testHen1)
                .status(PairStatus.READY_FOR_EGG_LAYING)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .startDate(LocalDate.now(IST).minusDays(10))
                .eggLayingStartedAt(LocalDateTime.now(IST).minusDays(7))
                .build());

        testPair2 = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("PAIR-002")
                .maleChicken(testRooster)
                .femaleChicken(testHen2)
                .status(PairStatus.READY_FOR_EGG_LAYING)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .startDate(LocalDate.now(IST).minusDays(8))
                .eggLayingStartedAt(LocalDateTime.now(IST).minusDays(5))
                .build());

        eggCollectionService.createEggCollectionFromPairing(testPair1);
        eggCollectionService.createEggCollectionFromPairing(testPair2);

        testCollection1 = eggCollectionRepository.findAll().stream()
                .filter(c -> c.getFemaleChicken().getId().equals(testHen1.getId()))
                .findFirst().orElseThrow();

        testCollection2 = eggCollectionRepository.findAll().stream()
                .filter(c -> c.getFemaleChicken().getId().equals(testHen2.getId()))
                .findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Hatching Eligibility: 8 total / 0 damaged => 8 undamaged => ELIGIBLE (>= 8)")
    void testHatchingEligibility_8Total_0Damaged_IsEligible() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(8)
                .brokenEggs(0)
                .damagedEggs(0)
                .collectionDate(LocalDate.now(IST))
                .remarks("Batch 1 collection")
                .build());

        List<EligibleHenHatchingResponse> eligibleHens = hatchingService.getEligibleHensForNaturalHatching();
        assertThat(eligibleHens).anyMatch(h -> h.getHenId().equals(testHen1.getId()) && h.getEligibleEggsAvailable() == 8);
    }

    @Test
    @DisplayName("Hatching Eligibility: 9 total / 1 damaged => 8 undamaged => ELIGIBLE (>= 8)")
    void testHatchingEligibility_9Total_1Damaged_IsEligible() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(9)
                .brokenEggs(0)
                .damagedEggs(1)
                .collectionDate(LocalDate.now(IST))
                .remarks("9 total, 1 cracked")
                .build());

        List<EligibleHenHatchingResponse> eligibleHens = hatchingService.getEligibleHensForNaturalHatching();
        assertThat(eligibleHens).anyMatch(h -> h.getHenId().equals(testHen1.getId()) && h.getEligibleEggsAvailable() == 8);
    }

    @Test
    @DisplayName("Hatching Eligibility: 8 total / 1 damaged => 7 undamaged => NOT ELIGIBLE (< 8)")
    void testHatchingEligibility_8Total_1Damaged_NotEligible() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(8)
                .brokenEggs(0)
                .damagedEggs(1)
                .collectionDate(LocalDate.now(IST))
                .remarks("8 total, 1 broken")
                .build());

        List<EligibleHenHatchingResponse> eligibleHens = hatchingService.getEligibleHensForNaturalHatching();
        assertThat(eligibleHens).noneMatch(h -> h.getHenId().equals(testHen1.getId()));
    }

    @Test
    @DisplayName("Continuous Collection: Reaching 8 eggs does NOT stop egg collection (9th and 10th eggs can be recorded)")
    void testReaching8EggsDoesNotStopEggCollection() {
        // Record 8 eggs on day 1
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(8)
                .damagedEggs(0)
                .collectionDate(LocalDate.now(IST).minusDays(2))
                .build());

        // Hen reaches 8 eggs -> eligible for natural hatching recommendation
        List<EligibleHenHatchingResponse> eligible1 = hatchingService.getEligibleHensForNaturalHatching();
        assertThat(eligible1).anyMatch(h -> h.getHenId().equals(testHen1.getId()) && h.getEligibleEggsAvailable() == 8);

        // Record 9th egg on day 2 (egg collection continues!)
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(1)
                .damagedEggs(0)
                .collectionDate(LocalDate.now(IST).minusDays(1))
                .build());

        // Record 10th egg on day 3 (egg collection continues!)
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(1)
                .damagedEggs(0)
                .collectionDate(LocalDate.now(IST))
                .build());

        // Total undamaged eggs is now 10, collection still ACTIVE, queue item present
        List<EligibleHenHatchingResponse> eligible2 = hatchingService.getEligibleHensForNaturalHatching();
        assertThat(eligible2).anyMatch(h -> h.getHenId().equals(testHen1.getId()) && h.getEligibleEggsAvailable() == 10);

        EggCollection refreshedCol = eggCollectionRepository.findById(testCollection1.getId()).orElseThrow();
        assertThat(refreshedCol.getStatus()).isEqualTo(EggCollectionStatus.ACTIVE);
    }

    @Test
    @DisplayName("Hatching Eligibility: 10 total / 3 damaged => 7 undamaged => NOT ELIGIBLE (< 8)")
    void testHatchingEligibility_10Total_3Damaged_NotEligible() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(10)
                .brokenEggs(0)
                .damagedEggs(3)
                .collectionDate(LocalDate.now(IST))
                .remarks("10 total, 3 damaged")
                .build());

        List<EligibleHenHatchingResponse> eligibleHens = hatchingService.getEligibleHensForNaturalHatching();
        assertThat(eligibleHens).noneMatch(h -> h.getHenId().equals(testHen1.getId()));
    }

    @Test
    @DisplayName("Stop Egg Laying: Hen with 1 egg cannot stop laying (requires >= 2 eggs)")
    void testStopEggLaying_1Egg_ThrowsValidationException() {
        // Record only 1 egg
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen1)
                .recordDate(LocalDate.now(IST))
                .numberOfEggs(1)
                .damagedEggs(0)
                .remarks("1 egg recorded")
                .build());

        // Attempt stop laying when total eggs = 1 and no active collection
        eggCollectionRepository.deleteAll();

        assertThatThrownBy(() -> eggCollectionService.stopEggLaying(
                testHen1.getId(),
                StopEggLayingRequest.builder().reason("Attempting stop at 1 egg").build(),
                "farm_manager@test.com"
        )).isInstanceOf(ValidationException.class)
          .hasMessageContaining("Stop Egg Laying is only available after a hen has collected at least 2 eggs.");
    }

    @Test
    @DisplayName("Stop Egg Laying: Hen with 2 or 3 eggs can stop laying without reaching 8 eggs")
    void testStopEggLaying_PartialEggs_Success() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(3)
                .brokenEggs(0)
                .damagedEggs(0)
                .collectionDate(LocalDate.now(IST))
                .remarks("3 eggs recorded")
                .build());

        eggCollectionQueueService.generateTodayQueue();
        assertThat(eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(LocalDate.now(IST), testHen1.getId())).isPresent();

        EggCollectionResponse response = eggCollectionService.stopEggLaying(
                testHen1.getId(),
                StopEggLayingRequest.builder().reason("Hen resting cycle").build(),
                "farm_manager@test.com"
        );

        assertThat(response.getStatus()).isEqualTo(EggCollectionStatus.COMPLETED);

        // Verify pairing is marked COMPLETED
        BreedingPair updatedPair = breedingPairRepository.findById(testPair1.getId()).orElseThrow();
        assertThat(updatedPair.getStatus()).isEqualTo(PairStatus.COMPLETED);

        // Verify collection is marked COMPLETED
        List<EggCollection> collections = eggCollectionRepository.findAll();
        assertThat(collections).anyMatch(c -> c.getFemaleChicken().getId().equals(testHen1.getId()) && c.getStatus() == EggCollectionStatus.COMPLETED);

        // Verify today's queue item is removed
        assertThat(eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(LocalDate.now(IST), testHen1.getId())).isEmpty();

        // Verify timeline event logged
        List<ChickenTimelineEvent> timelineEvents = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(testHen1.getId());
        assertThat(timelineEvents).anyMatch(e -> "EGG_LAYING_STOPPED".equals(e.getEventType()));

        // Verify historical egg records and items are strictly preserved
        List<EggRecord> records = eggRecordRepository.findByHenId(testHen1.getId());
        assertThat(records).isNotEmpty();
        assertThat(records.get(0).getNumberOfEggs()).isEqualTo(3);
    }

    @Test
    @DisplayName("Stop Egg Laying: Cannot stop egg laying if hen is actively brooding natural hatching batch")
    void testStopEggLaying_ActiveBrooding_ThrowsValidationException() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(8)
                .brokenEggs(0)
                .damagedEggs(0)
                .collectionDate(LocalDate.now(IST))
                .build());

        EggBatch eggBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-TEST-001")
                .sourceHen(testHen1)
                .batchDate(LocalDate.now(IST))
                .batchNumber(1)
                .totalEggs(8)
                .goodEggs(8)
                .status(EggBatchStatus.COMPLETED)
                .build());

        incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("HB-NAT-001")
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .eggBatch(eggBatch)
                .status(IncubatorStatus.ACTIVE)
                .startDate(LocalDate.now(IST))
                .expectedHatchDate(LocalDate.now(IST).plusDays(21))
                .sourceHen(testHen1)
                .broodyHen(testHen1)
                .build());

        assertThatThrownBy(() -> eggCollectionService.stopEggLaying(
                testHen1.getId(),
                StopEggLayingRequest.builder().reason("Stop while brooding").build(),
                "farm_manager@test.com"
        )).isInstanceOf(ValidationException.class)
          .hasMessageContaining("This hen is currently brooding eggs");
    }

    @Test
    @DisplayName("Stop Egg Laying: Stopped hen is excluded from subsequent daily queue generation and other hens remain active")
    void testStopEggLaying_ExcludedFromFutureQueueGeneration() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(2)
                .collectionDate(LocalDate.now(IST))
                .build());

        eggCollectionService.stopEggLaying(
                testHen1.getId(),
                StopEggLayingRequest.builder().reason("Hen retired").build(),
                "admin@farm.com"
        );

        EggQueueSummaryResponse queueSummary = eggCollectionQueueService.generateTodayQueue();
        assertThat(queueSummary.getItems()).noneMatch(item -> item.getChickenId().equals(testHen1.getId()));
        assertThat(queueSummary.getItems()).anyMatch(item -> item.getChickenId().equals(testHen2.getId()));
    }

    @Test
    @DisplayName("Stop Egg Laying: Idempotent repeat request returns safely without duplicate actions")
    void testStopEggLaying_Idempotent_RepeatRequest() {
        eggCollectionService.recordDailyEggs(DailyEggRecordRequest.builder()
                .eggCollectionId(testCollection1.getId())
                .numberOfEggs(2)
                .collectionDate(LocalDate.now(IST))
                .build());

        EggCollectionResponse firstResponse = eggCollectionService.stopEggLaying(
                testHen1.getId(),
                StopEggLayingRequest.builder().reason("First request").build(),
                "admin@farm.com"
        );
        assertThat(firstResponse.getStatus()).isEqualTo(EggCollectionStatus.COMPLETED);

        // Second stop request
        EggCollectionResponse secondResponse = eggCollectionService.stopEggLaying(
                testHen1.getId(),
                StopEggLayingRequest.builder().reason("Repeat request").build(),
                "admin@farm.com"
        );
        assertThat(secondResponse.getStatus()).isEqualTo(EggCollectionStatus.COMPLETED);

        // Verify timeline events has only 1 EGG_LAYING_STOPPED event
        List<ChickenTimelineEvent> events = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(testHen1.getId());
        long stopEventsCount = events.stream().filter(e -> "EGG_LAYING_STOPPED".equals(e.getEventType())).count();
        assertThat(stopEventsCount).isEqualTo(1);
    }

    @Test
    @DisplayName("Egg Batch Management: Excludes zero-egg placeholders, orphan batches, and brooding/hatching batches")
    void testEggBatchManagement_FiltersOrphanZeroEggAndBroodingBatches() {
        // 1. Valid batch
        EggBatch validBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-TEST-VALID-01")
                .sourceHen(testHen1)
                .batchDate(LocalDate.now(IST))
                .totalEggs(10)
                .goodEggs(10)
                .damagedEggs(0)
                .brokenEggs(0)
                .crackedEggs(0)
                .doubleYolkEggs(0)
                .selectedForHatching(0)
                .selectedForSale(0)
                .selectedForHomeUse(0)
                .status(EggBatchStatus.ACTIVE)
                .purpose(EggPurpose.MARKET)
                .build());

        // 2. Zero-egg placeholder batch
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-TEST-ZERO-01")
                .sourceHen(testHen1)
                .batchDate(LocalDate.now(IST))
                .totalEggs(0)
                .goodEggs(0)
                .damagedEggs(0)
                .brokenEggs(0)
                .crackedEggs(0)
                .doubleYolkEggs(0)
                .selectedForHatching(0)
                .selectedForSale(0)
                .selectedForHomeUse(0)
                .status(EggBatchStatus.CREATED)
                .purpose(EggPurpose.HATCHING)
                .build());

        // 3. Orphan batch (null hen)
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-TEST-ORPHAN-01")
                .sourceHen(null)
                .batchDate(LocalDate.now(IST))
                .totalEggs(5)
                .goodEggs(5)
                .damagedEggs(0)
                .brokenEggs(0)
                .crackedEggs(0)
                .doubleYolkEggs(0)
                .selectedForHatching(0)
                .selectedForSale(0)
                .selectedForHomeUse(0)
                .status(EggBatchStatus.ACTIVE)
                .purpose(EggPurpose.MARKET)
                .build());

        // 4. Brooding / Hatching batch
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-NAT-BROODING-01")
                .sourceHen(testHen1)
                .batchDate(LocalDate.now(IST))
                .totalEggs(8)
                .goodEggs(8)
                .damagedEggs(0)
                .brokenEggs(0)
                .crackedEggs(0)
                .doubleYolkEggs(0)
                .selectedForHatching(8)
                .selectedForSale(0)
                .selectedForHomeUse(0)
                .status(EggBatchStatus.BROODING)
                .purpose(EggPurpose.HATCHING)
                .build());

        org.springframework.data.domain.Page<BatchSummaryResponse> page = eggCollectionService.getEggBatches(org.springframework.data.domain.PageRequest.of(0, 50));
        List<BatchSummaryResponse> batches = page.getContent();

        assertThat(batches).anyMatch(b -> b.getBatchCode().equals("EB-TEST-VALID-01"));
        assertThat(batches).noneMatch(b -> b.getBatchCode().equals("EB-TEST-ZERO-01"));
        assertThat(batches).noneMatch(b -> b.getBatchCode().equals("EB-TEST-ORPHAN-01"));
        assertThat(batches).noneMatch(b -> b.getBatchCode().equals("EB-NAT-BROODING-01"));

        BatchSummaryResponse validResponse = batches.stream().filter(b -> b.getBatchCode().equals("EB-TEST-VALID-01")).findFirst().orElse(null);
        assertThat(validResponse).isNotNull();
        assertThat(validResponse.getSourceHenId()).isEqualTo(testHen1.getId());
        assertThat(validResponse.getSourceHenCode()).isEqualTo(testHen1.getChickenCode());
        assertThat(validResponse.getSourceHenName()).isEqualTo(testHen1.getName());
    }
}
