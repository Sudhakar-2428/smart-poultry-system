package com.poultry.backend.service;

import com.poultry.backend.dto.BreedingPairResponse;
import com.poultry.backend.dto.EggRecordRequest;
import com.poultry.backend.dto.EggRecordResponse;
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
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class BreedingPairEggLayingIntegrationTest {

    @Autowired
    private BreedingPairService breedingPairService;

    @Autowired
    private EggService eggService;

    @Autowired
    private BreedingPairRepository breedingPairRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggCollectionRepository eggCollectionRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    private Chicken hen;
    private Chicken rooster;
    private BreedingPair pair;

    @BeforeEach
    void setUp() {
        hen = Chicken.builder()
                .chickenCode("CHK-000006")
                .name("Hen 6")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now().minusMonths(8))
                .build();
        hen = chickenRepository.save(hen);

        rooster = Chicken.builder()
                .chickenCode("CHK-000002")
                .name("Cobb Rooster 1")
                .gender(Gender.MALE)
                .category(ChickenCategory.ROOSTER)
                .breed(Breed.COBB_500)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now().minusMonths(10))
                .build();
        rooster = chickenRepository.save(rooster);

        pair = BreedingPair.builder()
                .pairCode("PAIR-CHK-000006-000002")
                .femaleChicken(hen)
                .maleChicken(rooster)
                .startDate(LocalDate.now().minusDays(10))
                .status(PairStatus.READY_FOR_EGG_LAYING)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .pairingType(PairingType.NATURAL)
                .build();
        pair = breedingPairRepository.save(pair);
    }

    @Test
    @DisplayName("1. Egg Laying activation succeeds for an eligible pairing & NO fake egg records are created")
    void testTriggerEggLayingIntegration_Success_NoFakeEggRecords() {
        BreedingPairResponse response = breedingPairService.triggerEggLaying(pair.getId());

        assertNotNull(response);
        assertEquals(PairStatus.TRANSFERRED, response.getStatus());

        // Verify EggCollection was created in ACTIVE state with 0 initial eggs
        List<EggCollection> collections = eggCollectionRepository.findAll((root, query, cb) ->
                cb.equal(root.get("femaleChicken").get("id"), hen.getId())
        );
        assertEquals(1, collections.size());
        assertEquals(EggCollectionStatus.ACTIVE, collections.get(0).getStatus());
        assertEquals(0, collections.get(0).getTodayEggCount());
        assertEquals(0, collections.get(0).getTotalEggCount());

        // Verify EggBatch was created with 0 initial eggs
        List<EggBatch> batches = eggBatchRepository.findAll();
        assertFalse(batches.isEmpty());
        EggBatch createdBatch = batches.stream()
                .filter(b -> b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId()))
                .findFirst()
                .orElse(null);
        assertNotNull(createdBatch);
        assertEquals(EggBatchStatus.ACTIVE, createdBatch.getStatus());
        assertEquals(0, createdBatch.getTotalEggs());
        assertNotNull(createdBatch.getExpectedHatchDate());
        assertEquals(EggPurpose.HATCHING, createdBatch.getPurpose());

        // Verify ZERO fake EggRecord was created (Daily recording happens in Egg Tracking)
        List<EggRecord> records = eggRecordRepository.findByHenId(hen.getId());
        assertTrue(records.isEmpty(), "Egg laying activation must NOT create a fake daily egg record.");
    }

    @Test
    @DisplayName("2. Egg Laying activation fails before 3-day waiting period")
    void testTriggerEggLaying_FailsBefore3DayWaitingPeriod() {
        BreedingPair freshPair = BreedingPair.builder()
                .pairCode("PAIR-FRESH-01")
                .femaleChicken(hen)
                .maleChicken(rooster)
                .startDate(LocalDate.now()) // 0 days old
                .status(PairStatus.ACTIVE)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .pairingType(PairingType.NATURAL)
                .build();
        freshPair = breedingPairRepository.save(freshPair);

        final Long freshPairId = freshPair.getId();
        ValidationException ex = assertThrows(ValidationException.class, () ->
                breedingPairService.triggerEggLaying(freshPairId)
        );
        assertTrue(ex.getMessage().contains("Waiting period of 3 days required"));
    }

    @Test
    @DisplayName("3. Idempotency: Triggering Egg Laying multiple times returns success without duplicate constraint errors")
    void testTriggerEggLaying_Idempotent_NoDuplicates() {
        // First activation
        BreedingPairResponse res1 = breedingPairService.triggerEggLaying(pair.getId());
        assertNotNull(res1);
        assertEquals(PairStatus.TRANSFERRED, res1.getStatus());

        // Second activation (e.g. double-click / retry)
        BreedingPairResponse res2 = breedingPairService.triggerEggLaying(pair.getId());
        assertNotNull(res2);
        assertEquals(PairStatus.TRANSFERRED, res2.getStatus());

        // Verify only 1 EggCollection exists
        List<EggCollection> collections = eggCollectionRepository.findAll((root, query, cb) ->
                cb.equal(root.get("femaleChicken").get("id"), hen.getId())
        );
        assertEquals(1, collections.size());
    }

    @Test
    @DisplayName("4. Egg Laying activation cannot activate an inactive or completed pairing")
    void testTriggerEggLaying_FailsOnInactivePair() {
        pair.setStatus(PairStatus.COMPLETED);
        breedingPairRepository.save(pair);

        ValidationException ex = assertThrows(ValidationException.class, () ->
                breedingPairService.triggerEggLaying(pair.getId())
        );
        assertTrue(ex.getMessage().contains("Cannot activate egg laying for an inactive"));
    }

    @Test
    @DisplayName("5. Egg Laying activation fails if mother hen is inactive or dead")
    void testTriggerEggLaying_FailsOnInactiveHen() {
        hen.setStatus(ChickenStatus.SOLD);
        chickenRepository.save(hen);

        ValidationException ex = assertThrows(ValidationException.class, () ->
                breedingPairService.triggerEggLaying(pair.getId())
        );
        assertTrue(ex.getMessage().contains("Mother hen is not active"));
    }

    @Test
    @DisplayName("6. Egg Laying activation fails if partner rooster is inactive")
    void testTriggerEggLaying_FailsOnInactiveRooster() {
        rooster.setStatus(ChickenStatus.DEAD);
        chickenRepository.save(rooster);

        ValidationException ex = assertThrows(ValidationException.class, () ->
                breedingPairService.triggerEggLaying(pair.getId())
        );
        assertTrue(ex.getMessage().contains("Partner rooster is not active"));
    }

    @Autowired
    private EggCollectionService eggCollectionService;

    @Autowired
    private EggCollectionQueueRepository queueRepository;

    @Test
    @DisplayName("8. Hen automatically appears in getEligibleLayingHens and today's queue after triggerEggLaying")
    void testTriggerEggLaying_HenAutomaticallyAppearsInEligibleHensAndTodayQueue() {
        // Before activation: Hen is not yet TRANSFERRED
        // Activate egg laying
        BreedingPairResponse pairRes = breedingPairService.triggerEggLaying(pair.getId());
        assertEquals(PairStatus.TRANSFERRED, pairRes.getStatus());

        // Verify hen is in eligible laying hens
        List<com.poultry.backend.dto.EggCollectionDTOs.EligibleHenResponse> eligibleHens = eggCollectionService.getEligibleLayingHens();
        assertFalse(eligibleHens.isEmpty());
        com.poultry.backend.dto.EggCollectionDTOs.EligibleHenResponse eligible = eligibleHens.stream()
                .filter(h -> h.getHenId().equals(hen.getId()))
                .findFirst()
                .orElse(null);

        assertNotNull(eligible);
        assertEquals(hen.getChickenCode(), eligible.getHenCode());
        assertEquals("CHK-000002", eligible.getRoosterCode());
        assertEquals("PAIR-CHK-000006-000002", eligible.getPairCode());
        assertTrue(eligible.getEggLayingActive());

        // Verify queue item exists for today
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        List<EggCollectionQueueItem> queueItems = queueRepository.findByQueueDate(today);
        Optional<EggCollectionQueueItem> queueItemOpt = queueItems.stream()
                .filter(i -> i.getChickenId().equals(hen.getId()))
                .findFirst();

        assertTrue(queueItemOpt.isPresent());
        assertEquals("PENDING", queueItemOpt.get().getStatus());
        assertEquals("PAIR-CHK-000006-000002", queueItemOpt.get().getPairingCode());
    }

    @Test
    @DisplayName("9. Unpaired hen does not appear in eligible hens list when active pairing exists")
    void testUnpairedHenDoesNotAppearInEligibleHensWhenPairingExists() {
        // Create an unpaired active female hen
        Chicken unpairedHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-999999")
                .name("Unpaired Hen")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .build());

        // Activate egg laying for the paired hen
        breedingPairService.triggerEggLaying(pair.getId());

        List<com.poultry.backend.dto.EggCollectionDTOs.EligibleHenResponse> eligibleHens = eggCollectionService.getEligibleLayingHens();
        List<String> eligibleCodes = eligibleHens.stream()
                .map(com.poultry.backend.dto.EggCollectionDTOs.EligibleHenResponse::getHenCode)
                .toList();

        assertTrue(eligibleCodes.contains(hen.getChickenCode()));
        assertFalse(eligibleCodes.contains(unpairedHen.getChickenCode()), "Unpaired hen must NOT appear in eligible egg collection list.");
    }

    @Test
    @DisplayName("10. Hen is activated, and worker can subsequently record actual daily eggs in Egg Tracking")
    void testTriggerEggLaying_FollowedByActualDailyEggRecording() {
        // Step 1: Worker activates Egg Laying on Pairing page
        BreedingPairResponse pairRes = breedingPairService.triggerEggLaying(pair.getId());
        assertEquals(PairStatus.TRANSFERRED, pairRes.getStatus());

        // Step 2: Worker records real daily collection in Egg Tracking
        EggRecordRequest eggRequest = EggRecordRequest.builder()
                .henId(hen.getId())
                .recordDate(LocalDate.now())
                .numberOfEggs(5)
                .damagedEggs(1)
                .remarks("First day laying after 3-day pairing waiting period")
                .build();

        EggRecordResponse eggResponse = eggService.recordDailyEggs(eggRequest);
        assertNotNull(eggResponse);
        assertEquals(5, eggResponse.getNumberOfEggs());
        assertEquals(1, eggResponse.getDamagedEggs());

        // Step 3: Verify single legitimate EggRecord in DB
        List<EggRecord> records = eggRecordRepository.findByHenId(hen.getId());
        assertEquals(1, records.size());
        assertEquals(5, records.get(0).getNumberOfEggs());
    }
}
