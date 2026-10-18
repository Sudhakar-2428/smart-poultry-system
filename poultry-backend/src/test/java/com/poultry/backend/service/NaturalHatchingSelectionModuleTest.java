package com.poultry.backend.service;

import com.poultry.backend.dto.NaturalHatchingDTOs;
import com.poultry.backend.dto.IncubatorResponse;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import com.poultry.backend.util.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
public class NaturalHatchingSelectionModuleTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private HatchingService hatchingService;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private BreedingPairRepository breedingPairRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private ChickenTimelineRepository chickenTimelineRepository;

    private Chicken henA;
    private Chicken henB;
    private Chicken rooster1;
    private BreedingPair pairA;

    @BeforeEach
    void setUp() {
        henA = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .name("Mother Hen 213")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(300))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        henB = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000245")
                .name("Mother Hen 245")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(300))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        rooster1 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000198")
                .name("Alpha Rooster")
                .gender(Gender.MALE)
                .category(ChickenCategory.ROOSTER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(360))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        pairA = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("PAIR-213-198")
                .femaleChicken(henA)
                .maleChicken(rooster1)
                .startDate(LocalDate.now(IST_ZONE).minusDays(30))
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .status(PairStatus.ACTIVE)
                .build());
    }

    @Test
    @DisplayName("1 & 2. Ready to Hatch availability: Unavailable at 7 eggs, Available at 8 eggs (>= 8 threshold)")
    void test1_2_ReadyToHatchAvailabilityThreshold() {
        // Record 7 eggs for Hen A
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(3))
                .numberOfEggs(7)
                .damagedEggs(0)
                .build());

        NaturalHatchingDTOs.EligibleHenHatchingResponse info7 = hatchingService.getEligibleHatchingInfoForHen(henA.getId());
        assertEquals(7, info7.getTotalEggsCollected());
        assertEquals(7, info7.getEligibleEggsAvailable());
        assertTrue(info7.getEligibleEggsAvailable() < 8, "7 eggs must be < 8");

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> eligibleList7 = hatchingService.getEligibleHensForNaturalHatching();
        assertFalse(eligibleList7.stream().anyMatch(h -> h.getHenId().equals(henA.getId())), "Hen with 7 eggs must NOT be in eligible list");

        // Add 1 more egg -> total = 8
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(1))
                .numberOfEggs(1)
                .damagedEggs(0)
                .build());

        NaturalHatchingDTOs.EligibleHenHatchingResponse info8 = hatchingService.getEligibleHatchingInfoForHen(henA.getId());
        assertEquals(8, info8.getTotalEggsCollected());
        assertEquals(8, info8.getEligibleEggsAvailable());
        assertTrue(info8.getEligibleEggsAvailable() >= 8, "8 eggs must satisfy >= 8 threshold");

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> eligibleList8 = hatchingService.getEligibleHensForNaturalHatching();
        assertTrue(eligibleList8.stream().anyMatch(h -> h.getHenId().equals(henA.getId())), "Hen with 8 eggs MUST be in eligible list");
    }

    @Test
    @DisplayName("2b. Hen with 10 eggs is eligible; damaged eggs reduce eligibility below threshold")
    void testDamagedEggsReduceEligibility() {
        // Hen A: 9 total, 2 damaged -> 7 eligible (< 8 -> not eligible)
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(2))
                .numberOfEggs(9)
                .damagedEggs(2)
                .build());

        NaturalHatchingDTOs.EligibleHenHatchingResponse info = hatchingService.getEligibleHatchingInfoForHen(henA.getId());
        assertEquals(9, info.getTotalEggsCollected());
        assertEquals(2, info.getDamagedEggs());
        assertEquals(7, info.getEligibleEggsAvailable());

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> list = hatchingService.getEligibleHensForNaturalHatching();
        assertFalse(list.stream().anyMatch(h -> h.getHenId().equals(henA.getId())));

        // Add 3 more eggs -> 12 total, 2 damaged -> 10 eligible (>= 8 -> eligible)
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(1))
                .numberOfEggs(3)
                .damagedEggs(0)
                .build());

        NaturalHatchingDTOs.EligibleHenHatchingResponse info10 = hatchingService.getEligibleHatchingInfoForHen(henA.getId());
        assertEquals(12, info10.getTotalEggsCollected());
        assertEquals(2, info10.getDamagedEggs());
        assertEquals(10, info10.getEligibleEggsAvailable());

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> list10 = hatchingService.getEligibleHensForNaturalHatching();
        assertTrue(list10.stream().anyMatch(h -> h.getHenId().equals(henA.getId())));
    }

    @Test
    @DisplayName("2c. Paired rooster correctly loaded when pairing status is TRANSFERRED or READY_FOR_EGG_LAYING")
    void testPairedRoosterLoadedForTransferredPairing() {
        pairA.setStatus(PairStatus.TRANSFERRED);
        breedingPairRepository.save(pairA);

        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(1))
                .numberOfEggs(10)
                .damagedEggs(0)
                .build());

        NaturalHatchingDTOs.EligibleHenHatchingResponse info = hatchingService.getEligibleHatchingInfoForHen(henA.getId());
        assertEquals(rooster1.getId(), info.getPairedRoosterId());
        assertEquals("CHK-000198", info.getPairedRoosterCode());
        assertEquals("TRANSFERRED", info.getPairingStatus());

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> list = hatchingService.getEligibleHensForNaturalHatching();
        NaturalHatchingDTOs.EligibleHenHatchingResponse henItem = list.stream()
                .filter(h -> h.getHenId().equals(henA.getId()))
                .findFirst().orElse(null);
        assertNotNull(henItem);
        assertEquals(rooster1.getId(), henItem.getPairedRoosterId());
        assertEquals("CHK-000198", henItem.getPairedRoosterCode());
    }

    @Test
    @DisplayName("3, 4, 5, 6. Damaged egg exclusion, hen isolation, and paired rooster retrieval")
    void test3_4_5_6_AuthoritativeCalculationAndHenIsolation() {
        // Hen A: 12 total, 3 damaged -> 9 eligible
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(5))
                .numberOfEggs(5)
                .damagedEggs(1)
                .build());
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(4))
                .numberOfEggs(7)
                .damagedEggs(2)
                .build());

        // Hen B: 18 total, 0 damaged -> 18 eligible
        eggRecordRepository.save(EggRecord.builder()
                .hen(henB)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(5))
                .numberOfEggs(18)
                .damagedEggs(0)
                .build());

        NaturalHatchingDTOs.EligibleHenHatchingResponse infoA = hatchingService.getEligibleHatchingInfoForHen(henA.getId());
        assertEquals(12, infoA.getTotalEggsCollected());
        assertEquals(3, infoA.getDamagedEggs());
        assertEquals(9, infoA.getNotDamagedEggs());
        assertEquals(9, infoA.getEligibleEggsAvailable());
        assertEquals(rooster1.getId(), infoA.getPairedRoosterId());
        assertEquals("CHK-000198", infoA.getPairedRoosterCode());

        NaturalHatchingDTOs.EligibleHenHatchingResponse infoB = hatchingService.getEligibleHatchingInfoForHen(henB.getId());
        assertEquals(18, infoB.getTotalEggsCollected());
        assertEquals(0, infoB.getDamagedEggs());
        assertEquals(18, infoB.getEligibleEggsAvailable());
        assertNull(infoB.getPairedRoosterId(), "Hen B without pair must have null rooster ID");
    }

    @Test
    @DisplayName("7, 8, 9, 10, 11, 13, 17. Hatching batch creation, validation rules, dates, and audit logging")
    void test7_to_17_StartNaturalHatchingBatchCreation() {
        // Record 12 total, 3 damaged -> 9 eligible
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(2))
                .numberOfEggs(12)
                .damagedEggs(3)
                .build());

        // Validation Rule 8: Zero eggs rejected
        assertThrows(ValidationException.class, () -> {
            hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                    .henId(henA.getId())
                    .eggsKeptForHatching(0)
                    .build());
        });

        // Validation Rule 7: Exceeding eligible eggs (9) rejected
        assertThrows(ValidationException.class, () -> {
            hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                    .henId(henA.getId())
                    .eggsKeptForHatching(10)
                    .build());
        });

        // Valid Selection: 6 eggs kept out of 9 eligible
        IncubatorResponse response = hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                .henId(henA.getId())
                .eggsKeptForHatching(6)
                .notes("Coop A - Nest Box 1")
                .build());

        assertNotNull(response);
        assertNotNull(response.getId());
        assertEquals(IncubationMethod.NATURAL_BROODING, response.getIncubationMethod());
        assertEquals(IncubatorStatus.ACTIVE, response.getStatus());
        assertEquals(henA.getId(), response.getSourceHenId());
        assertEquals(henA.getId(), response.getBroodyHenId());
        assertEquals(rooster1.getId(), response.getMaleChickenId());
        assertEquals(6, response.getTotalEggs());

        // Snapshot fields verification
        assertEquals(12, response.getTotalEggsCollected());
        assertEquals(3, response.getDamagedEggs());
        assertEquals(9, response.getNotDamagedEggs());
        assertEquals(9, response.getEligibleEggs());
        assertEquals(6, response.getEggsKeptForHatching());

        // Remaining eggs in snapshot: 9 eligible - 6 kept = 3
        assertEquals(3, response.getRemainingEggsSnapshot());
        // Remaining unhatched eggs in batch: 6 total set - 0 chicks born = 6
        assertEquals(6, response.getRemainingEggs());

        // Date calculations in IST
        LocalDate expectedToday = LocalDate.now(IST_ZONE);
        assertEquals(expectedToday, response.getStartDate());
        assertEquals(expectedToday.plusDays(21), response.getExpectedHatchDate());
        assertEquals(1, response.getCurrentDay());

        // Historical egg records must remain 100% intact (not deleted or modified)
        List<EggRecord> recordsAfter = eggRecordRepository.findByHenId(henA.getId());
        assertEquals(1, recordsAfter.size());
        assertEquals(12, recordsAfter.get(0).getNumberOfEggs());
        assertEquals(3, recordsAfter.get(0).getDamagedEggs());

        // Timeline Audit Event check
        List<ChickenTimelineEvent> events = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(henA.getId());
        boolean hasHatchAudit = events.stream().anyMatch(e -> "EGGS_SELECTED_FOR_HATCHING".equals(e.getEventType()));
        assertTrue(hasHatchAudit, "Timeline audit event EGGS_SELECTED_FOR_HATCHING must be created");
    }

    @Test
    @DisplayName("12. Prevent duplicate active hatching batch for same hen")
    void test12_PreventDuplicateActiveHatchingBatch() {
        // Record 10 eggs
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(2))
                .numberOfEggs(10)
                .damagedEggs(0)
                .build());

        // Start first batch
        IncubatorResponse batch1 = hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                .henId(henA.getId())
                .eggsKeptForHatching(6)
                .build());
        assertNotNull(batch1);

        // Attempting to start second batch while batch 1 is ACTIVE must throw DuplicateRecordException (409 Conflict)
        RuntimeException ex = assertThrows(RuntimeException.class, () -> {
            hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                    .henId(henA.getId())
                    .eggsKeptForHatching(4)
                    .build());
        });
        assertTrue(ex.getMessage().contains("already has an active natural hatching batch"));

        // Eligible info should reflect active state
        NaturalHatchingDTOs.EligibleHenHatchingResponse info = hatchingService.getEligibleHatchingInfoForHen(henA.getId());
        assertTrue(info.getHasActiveHatchingBatch());
        assertEquals(batch1.getId(), info.getActiveHatchingBatchId());
    }

    @Test
    @DisplayName("15. Multiple hatching batches over time recorded separately")
    void test15_MultipleBatchesOverTimeRecordedSeparately() {
        // Batch 1 in past
        eggRecordRepository.save(EggRecord.builder()
                .hen(henA)
                .recordDate(LocalDate.now(IST_ZONE).minusDays(100))
                .numberOfEggs(10)
                .damagedEggs(0)
                .build());

        IncubatorResponse batch1 = hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                .henId(henA.getId())
                .eggsKeptForHatching(6)
                .build());

        // Complete Batch 1
        hatchingService.completeHatching(batch1.getId(), NaturalHatchingDTOs.CompleteHatchingRequest.builder()
                .reason("Completed normally")
                .build(), "Worker1");

        // Batch 2 now
        IncubatorResponse batch2 = hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                .henId(henA.getId())
                .eggsKeptForHatching(4)
                .build());

        assertNotNull(batch2);
        assertNotEquals(batch1.getId(), batch2.getId());
        assertNotEquals(batch1.getBatchCode(), batch2.getBatchCode());
    }

    @Test
    @DisplayName("16. Roosters, chicks, inactive hens, and hens with active batches are excluded from eligible hens list")
    void testExclusionsFromEligibleHensList() {
        // Chick
        Chicken chick = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-CHICK-1")
                .name("Baby Chick")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.CHICK)
                .breed(Breed.COUNTRY_CHICKEN)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(10))
                .build());

        // Inactive / Sold Hen
        Chicken soldHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-SOLD-1")
                .name("Sold Hen")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .status(ChickenStatus.SOLD)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(200))
                .build());

        // Give them eggs
        eggRecordRepository.save(EggRecord.builder().hen(chick).recordDate(LocalDate.now(IST_ZONE).minusDays(1)).numberOfEggs(10).damagedEggs(0).build());
        eggRecordRepository.save(EggRecord.builder().hen(soldHen).recordDate(LocalDate.now(IST_ZONE).minusDays(1)).numberOfEggs(10).damagedEggs(0).build());
        eggRecordRepository.save(EggRecord.builder().hen(rooster1).recordDate(LocalDate.now(IST_ZONE).minusDays(1)).numberOfEggs(10).damagedEggs(0).build());
        eggRecordRepository.save(EggRecord.builder().hen(henA).recordDate(LocalDate.now(IST_ZONE).minusDays(1)).numberOfEggs(10).damagedEggs(0).build());

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> eligibleList = hatchingService.getEligibleHensForNaturalHatching();
        List<Long> eligibleHenIds = eligibleList.stream().map(NaturalHatchingDTOs.EligibleHenHatchingResponse::getHenId).toList();

        assertTrue(eligibleHenIds.contains(henA.getId()), "Active laying hen with 10 eggs must be eligible");
        assertFalse(eligibleHenIds.contains(chick.getId()), "Chick must NEVER be in eligible mother hen list");
        assertFalse(eligibleHenIds.contains(soldHen.getId()), "Sold / inactive hen must NEVER be in eligible list");
        assertFalse(eligibleHenIds.contains(rooster1.getId()), "Rooster must NEVER be in eligible mother hen list");

        // Now start active batch for Hen A -> Hen A must now be excluded from eligible list
        hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                .henId(henA.getId())
                .eggsKeptForHatching(6)
                .build());

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> eligibleListAfter = hatchingService.getEligibleHensForNaturalHatching();
        assertFalse(eligibleListAfter.stream().anyMatch(h -> h.getHenId().equals(henA.getId())),
                "Hen with active hatching batch must be excluded from eligible list");
    }

    @Test
    @DisplayName("Regression Test: Hen Data Synchronization Across Egg Tracking and Natural Hatching (Multiple Hens)")
    void testMultipleHensSynchronizationAndBatchRule() {
        // Hen A: 8 eligible (8 total, 0 damaged)
        eggRecordRepository.save(EggRecord.builder().hen(henA).recordDate(LocalDate.now(IST_ZONE).minusDays(2)).numberOfEggs(8).damagedEggs(0).build());

        // Hen B: 9 eligible (10 total, 1 damaged)
        eggRecordRepository.save(EggRecord.builder().hen(henB).recordDate(LocalDate.now(IST_ZONE).minusDays(2)).numberOfEggs(10).damagedEggs(1).build());

        // Create Hen C: 7 eligible (8 total, 1 damaged) -> should be excluded (<8)
        Chicken henC = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000300")
                .name("Mother Hen 300")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(200))
                .status(ChickenStatus.ACTIVE)
                .build());
        eggRecordRepository.save(EggRecord.builder().hen(henC).recordDate(LocalDate.now(IST_ZONE).minusDays(2)).numberOfEggs(8).damagedEggs(1).build());

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> eligibleHens = hatchingService.getEligibleHensForNaturalHatching();
        List<Long> ids = eligibleHens.stream().map(NaturalHatchingDTOs.EligibleHenHatchingResponse::getHenId).toList();

        assertTrue(ids.contains(henA.getId()), "Hen A with 8 eligible eggs must be in eligible list");
        assertTrue(ids.contains(henB.getId()), "Hen B with 9 eligible eggs must be in eligible list");
        assertFalse(ids.contains(henC.getId()), "Hen C with 7 eligible eggs must NOT be in eligible list");

        // Verify natural hatching endpoint returns both Hen A and Hen B
        assertEquals(2, eligibleHens.stream().filter(h -> h.getHenId().equals(henA.getId()) || h.getHenId().equals(henB.getId())).count());

        // Start hatching for Hen A -> Hen A moves to active hatching batch, Hen B remains eligible
        hatchingService.startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest.builder()
                .henId(henA.getId())
                .eggsKeptForHatching(8)
                .build());

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> eligibleAfterStart = hatchingService.getEligibleHensForNaturalHatching();
        List<Long> idsAfter = eligibleAfterStart.stream().map(NaturalHatchingDTOs.EligibleHenHatchingResponse::getHenId).toList();

        assertFalse(idsAfter.contains(henA.getId()), "Hen A now has active hatching batch and must be excluded from eligible candidates");
        assertTrue(idsAfter.contains(henB.getId()), "Hen B remains eligible for natural hatching");
    }
}
