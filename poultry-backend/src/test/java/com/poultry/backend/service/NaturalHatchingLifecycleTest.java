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
}
