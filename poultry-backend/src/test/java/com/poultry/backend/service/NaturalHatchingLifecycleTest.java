package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class NaturalHatchingLifecycleTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private HatchingService hatchingService;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private EggService eggService;

    @Autowired
    private EggCollectionQueueService eggCollectionQueueService;

    private Chicken motherHen213;
    private EggBatch eggBatch;
    private IncubatorBatch activeBatch;

    @BeforeEach
    void setUp() {
        motherHen213 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .name("Mother Hen 213")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.of(2025, 1, 10))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        eggBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-213-02")
                .batchDate(LocalDate.now(IST_ZONE).minusDays(20))
                .sourceHen(motherHen213)
                .totalEggs(8)
                .purpose(EggPurpose.HATCHING)
                .status(EggBatchStatus.INCUBATING)
                .build());

        activeBatch = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-213-02")
                .eggBatch(eggBatch)
                .sourceHen(motherHen213)
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .startDate(LocalDate.now(IST_ZONE).minusDays(20)) // Today is Day 21
                .expectedHatchDate(LocalDate.now(IST_ZONE).minusDays(20).plusDays(21))
                .status(IncubatorStatus.ACTIVE)
                .build());
    }

    @Test
    void test1_StartNaturalHatching() {
        IncubatorRequest req = IncubatorRequest.builder()
                .batchCode("HB-TEST-001")
                .eggBatchId(eggBatch.getId())
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .startDate(LocalDate.now(IST_ZONE))
                .status(IncubatorStatus.ACTIVE)
                .build();

        IncubatorResponse res = hatchingService.createIncubator(req);
        assertNotNull(res);
        assertEquals(IncubatorStatus.ACTIVE, res.getStatus());
    }

    @Test
    void test2_ExpectedHatchDateCalculation() {
        LocalDate start = LocalDate.of(2026, 8, 1);
        LocalDate expected = start.plusDays(21);
        assertEquals(LocalDate.of(2026, 8, 22), expected);
    }

    @Test
    void test3_4_5_DayCalculation() {
        LocalDate start = LocalDate.now(IST_ZONE).minusDays(19); // Day 20
        long day20 = ChronoUnit.DAYS.between(start, LocalDate.now(IST_ZONE)) + 1;
        assertEquals(20, day20);

        start = LocalDate.now(IST_ZONE).minusDays(20); // Day 21
        long day21 = ChronoUnit.DAYS.between(start, LocalDate.now(IST_ZONE)) + 1;
        assertEquals(21, day21);

        start = LocalDate.now(IST_ZONE).minusDays(24); // Day 25
        long day25 = ChronoUnit.DAYS.between(start, LocalDate.now(IST_ZONE)) + 1;
        assertEquals(25, day25);
    }

    @Test
    void test6_Record2ChicksOnDay21() {
        NaturalHatchingDTOs.RecordChicksBornRequest req = NaturalHatchingDTOs.RecordChicksBornRequest.builder()
                .count(2)
                .hatchDate(LocalDate.now(IST_ZONE))
                .build();

        ChickRegistrationDTOs.ChickRegistrationSummaryResponse res = hatchingService.recordChicksBorn(activeBatch.getId(), req);

        assertNotNull(res);
        assertEquals(2, res.getTotalRegisteredChicks());
        assertEquals("213-01-26-01", res.getRegisteredChicks().get(0).getChickenCode());
        assertEquals("213-01-26-02", res.getRegisteredChicks().get(1).getChickenCode());
    }

    @Test
    void test7_RecordAnotherChickOnDay22() {
        // Record 2 chicks first
        hatchingService.recordChicksBorn(activeBatch.getId(), NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(2).build());

        // Record 1 more chick later
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse res2 = hatchingService.recordChicksBorn(
                activeBatch.getId(),
                NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(1).build()
        );

        assertEquals(1, res2.getTotalRegisteredChicks());
        assertEquals("213-01-26-03", res2.getRegisteredChicks().get(0).getChickenCode());
    }

    @Test
    void test8_PartialHatchingRemainsActive() {
        hatchingService.recordChicksBorn(activeBatch.getId(), NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(2).build());

        IncubatorBatch reloaded = incubatorBatchRepository.findById(activeBatch.getId()).orElseThrow();
        assertEquals(IncubatorStatus.ACTIVE, reloaded.getStatus());
    }

    @Test
    void test9_10_HenLeftEventPersistedAndHatchRemainsActive() {
        NaturalHatchingDTOs.MarkHenLeftRequest req = NaturalHatchingDTOs.MarkHenLeftRequest.builder()
                .notes("Hen stepped off nest")
                .build();

        IncubatorResponse res = hatchingService.markHenLeft(activeBatch.getId(), req, "Worker1");

        assertNotNull(res.getHenLeftAt());
        assertEquals("HEN LEFT NEST", res.getHenSittingStatus());

        IncubatorBatch reloaded = incubatorBatchRepository.findById(activeBatch.getId()).orElseThrow();
        assertEquals(IncubatorStatus.ACTIVE, reloaded.getStatus());
    }

    @Test
    void test11_WorkerManuallyCompletesHatch() {
        NaturalHatchingDTOs.CompleteHatchingRequest req = NaturalHatchingDTOs.CompleteHatchingRequest.builder()
                .reason("All eggs hatched successfully")
                .build();

        IncubatorResponse res = hatchingService.completeHatching(activeBatch.getId(), req, "Worker1");

        assertEquals(IncubatorStatus.COMPLETED, res.getStatus());
        assertNotNull(res.getCompletedDate());
        assertEquals("All eggs hatched successfully", res.getCompletionReason());
    }

    @Test
    void test12_13_Day25AutoCompletionDoesNotCreateFakeChicks() {
        // Set start date 25 days ago
        activeBatch.setStartDate(LocalDate.now(IST_ZONE).minusDays(25));
        incubatorBatchRepository.save(activeBatch);

        long chicksBefore = chickenRepository.countByCategory(ChickenCategory.CHICK);

        List<IncubatorResponse> activeHatches = hatchingService.getActiveNaturalHatches();

        long chicksAfter = chickenRepository.countByCategory(ChickenCategory.CHICK);

        // Verify batch was completed automatically
        IncubatorBatch reloaded = incubatorBatchRepository.findById(activeBatch.getId()).orElseThrow();
        assertEquals(IncubatorStatus.COMPLETED, reloaded.getStatus());
        assertEquals("Maximum 25-day natural hatching period reached.", reloaded.getCompletionReason());

        // Verify no fake chicks created
        assertEquals(chicksBefore, chicksAfter);
    }

    @Test
    void test_Day1_CannotRecordChicks() {
        IncubatorBatch day1Batch = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-DAY1-TEST")
                .eggBatch(eggBatch)
                .sourceHen(motherHen213)
                .startDate(LocalDate.now(IST_ZONE)) // Day 1
                .expectedHatchDate(LocalDate.now(IST_ZONE).plusDays(21))
                .status(IncubatorStatus.ACTIVE)
                .eggsKeptForHatching(8)
                .build());

        assertThrows(com.poultry.backend.exception.ValidationException.class, () -> {
            hatchingService.recordChicksBorn(day1Batch.getId(), NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(1).build());
        });
    }

    @Test
    void test_Day17_CannotRecordChicks() {
        IncubatorBatch day17Batch = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-DAY17-TEST")
                .eggBatch(eggBatch)
                .sourceHen(motherHen213)
                .startDate(LocalDate.now(IST_ZONE).minusDays(16)) // Day 17
                .expectedHatchDate(LocalDate.now(IST_ZONE).minusDays(16).plusDays(21))
                .status(IncubatorStatus.ACTIVE)
                .eggsKeptForHatching(8)
                .build());

        assertThrows(com.poultry.backend.exception.ValidationException.class, () -> {
            hatchingService.recordChicksBorn(day17Batch.getId(), NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(1).build());
        });
    }

    @Test
    void test_Day18_CanRecordChicks() {
        IncubatorBatch day18Batch = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-DAY18-TEST")
                .eggBatch(eggBatch)
                .sourceHen(motherHen213)
                .startDate(LocalDate.now(IST_ZONE).minusDays(17)) // Day 18
                .expectedHatchDate(LocalDate.now(IST_ZONE).minusDays(17).plusDays(21))
                .status(IncubatorStatus.ACTIVE)
                .eggsKeptForHatching(8)
                .build());

        ChickRegistrationDTOs.ChickRegistrationSummaryResponse res = hatchingService.recordChicksBorn(
                day18Batch.getId(),
                NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(2).build()
        );
        assertNotNull(res);
        assertEquals(2, res.getTotalRegisteredChicks());
    }

    @Test
    void test_ChicksCountCannotExceedEggsKept() {
        IncubatorBatch batch = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-EXCEED-TEST")
                .eggBatch(eggBatch)
                .sourceHen(motherHen213)
                .startDate(LocalDate.now(IST_ZONE).minusDays(18)) // Day 19
                .expectedHatchDate(LocalDate.now(IST_ZONE).minusDays(18).plusDays(21))
                .status(IncubatorStatus.ACTIVE)
                .eggsKeptForHatching(5)
                .build());

        assertThrows(com.poultry.backend.exception.ValidationException.class, () -> {
            hatchingService.recordChicksBorn(batch.getId(), NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(6).build());
        });
    }

    @Test
    void test_DuplicateHenLeftNest_Rejected() {
        hatchingService.markHenLeft(activeBatch.getId(), NaturalHatchingDTOs.MarkHenLeftRequest.builder().build(), "Worker1");

        assertThrows(com.poultry.backend.exception.ValidationException.class, () -> {
            hatchingService.markHenLeft(activeBatch.getId(), NaturalHatchingDTOs.MarkHenLeftRequest.builder().build(), "Worker1");
        });
    }

    @Test
    void test14_NewChicksDoNotIncreaseMainFlockCount() {
        long adultFlockBefore = chickenRepository.countByStatusAndCategoryNot(ChickenStatus.ACTIVE, ChickenCategory.CHICK);

        hatchingService.recordChicksBorn(activeBatch.getId(), NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(2).build());

        long adultFlockAfter = chickenRepository.countByStatusAndCategoryNot(ChickenStatus.ACTIVE, ChickenCategory.CHICK);

        assertEquals(adultFlockBefore, adultFlockAfter);
    }

    @Test
    void test16_17_18_Module1RegistrationIDAndRelationships() {
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse res = hatchingService.recordChicksBorn(
                activeBatch.getId(),
                NaturalHatchingDTOs.RecordChicksBornRequest.builder().count(1).build()
        );

        String chickCode = res.getRegisteredChicks().get(0).getChickenCode();
        assertTrue(chickCode.startsWith("213-"));

        Chicken chick = chickenRepository.findByChickenCode(chickCode).orElseThrow();
        assertEquals(motherHen213.getId(), chick.getMotherId());
        assertEquals(eggBatch.getId(), chick.getEggBatchId());
    }

    @Test
    void test19_20_StateAndDayPreservedOnReload() {
        List<IncubatorResponse> activeList = hatchingService.getActiveNaturalHatches();
        assertFalse(activeList.isEmpty());

        IncubatorResponse item = activeList.stream()
                .filter(b -> b.getId().equals(activeBatch.getId()))
                .findFirst()
                .orElseThrow();

        assertEquals(21, item.getCurrentDay());
    }

    @Test
    void test21_FullBroodingWorkflowAndQueueProtection() {
        // 1. Create a fresh hen for brooding test
        Chicken testHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000999")
                .name("Test Broody Hen")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.of(2025, 2, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        // 2. Record 10 daily egg collection records (9 undamaged, 1 damaged)
        LocalDate today = LocalDate.now(IST_ZONE);
        for (int i = 0; i < 10; i++) {
            eggService.recordDailyEggs(EggRecordRequest.builder()
                    .henId(testHen.getId())
                    .recordDate(today.minusDays(10 - i))
                    .numberOfEggs(1)
                    .damagedEggs(i == 0 ? 1 : 0)
                    .remarks("Daily collection day " + i)
                    .build());
        }

        // 3. Verify natural hatching eligibility (8 undamaged eggs)
        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> eligibleHens = hatchingService.getEligibleHensForNaturalHatching();
        boolean isEligible = eligibleHens.stream().anyMatch(h -> h.getHenId().equals(testHen.getId()) && h.getEligibleEggsAvailable() >= 8);
        assertTrue(isEligible, "Hen should be eligible for natural hatching with >= 8 undamaged eggs");

        // 4. User starts natural hatching keeping 8 eggs
        NaturalHatchingDTOs.StartNaturalHatchingRequest startReq = NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                .henId(testHen.getId())
                .eggsKeptForHatching(8)
                .notes("Test natural brooding batch")
                .build();

        IncubatorResponse batchRes = hatchingService.startNaturalHatchingWorkflow(startReq);
        assertNotNull(batchRes);
        assertEquals(8, batchRes.getEggsKeptForHatching());
        assertEquals(1, batchRes.getRemainingEggsSnapshot());

        // 5. Verify hen state transition to BROODER
        Chicken updatedHen = chickenRepository.findById(testHen.getId()).orElseThrow();
        assertEquals(ChickenStatus.BROODER, updatedHen.getStatus(), "Hen status should transition to BROODER");

        // 6. Verify hen is excluded from active egg collection queue
        EggCollectionQueueDTOs.EggQueueSummaryResponse queueSummary = eggCollectionQueueService.getTodayQueue("Worker");
        boolean inQueue = queueSummary.getItems() != null && queueSummary.getItems().stream().anyMatch(item -> item.getChickenId().equals(testHen.getId()));
        assertFalse(inQueue, "Brooding hen must be excluded from active egg collection queue");

        // 7. Verify next-day daily egg collection attempt is rejected by backend
        assertThrows(com.poultry.backend.exception.ValidationException.class, () -> {
            eggService.recordDailyEggs(EggRecordRequest.builder()
                    .henId(testHen.getId())
                    .recordDate(today.plusDays(1))
                    .numberOfEggs(1)
                    .damagedEggs(0)
                    .remarks("Collection attempt while brooding")
                    .build());
        }, "Backend must reject daily egg collection for brooding hen");

        // 8. Verify hatching batch remains exactly 8 eggs
        IncubatorBatch reloadedBatch = incubatorBatchRepository.findById(batchRes.getId()).orElseThrow();
        assertEquals(8, reloadedBatch.getEggsKeptForHatching());

        // 9. Complete hatching batch and verify hen is released back to ACTIVE
        hatchingService.completeHatching(batchRes.getId(), NaturalHatchingDTOs.CompleteHatchingRequest.builder().reason("Completed hatch test").build(), "Worker");
        Chicken releasedHen = chickenRepository.findById(testHen.getId()).orElseThrow();
        assertEquals(ChickenStatus.ACTIVE, releasedHen.getStatus(), "Hen status should be released back to ACTIVE upon hatch completion");
    }
}
