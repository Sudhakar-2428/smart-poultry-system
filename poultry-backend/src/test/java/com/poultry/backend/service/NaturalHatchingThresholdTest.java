package com.poultry.backend.service;

import com.poultry.backend.dto.EggCollectionDTOs.EligibleHenResponse;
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
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class NaturalHatchingThresholdTest {

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private BreedingPairRepository breedingPairRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private EggCollectionRepository eggCollectionRepository;

    @Autowired
    private EggCollectionQueueRepository eggCollectionQueueRepository;

    @Autowired
    private EggCollectionService eggCollectionService;

    @Autowired
    private HatchingService hatchingService;

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private Chicken rooster;

    @BeforeEach
    void setUp() {
        eggCollectionQueueRepository.deleteAll();
        eggCollectionRepository.deleteAll();
        eggRecordRepository.deleteAll();
        breedingPairRepository.deleteAll();
        chickenRepository.deleteAll();

        rooster = chickenRepository.save(Chicken.builder()
                .chickenCode("ROOSTER-TEST")
                .name("Test Rooster")
                .gender(Gender.MALE)
                .category(ChickenCategory.ROOSTER)
                .breed(Breed.COUNTRY_CHICKEN)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now(IST).minusDays(180))
                .build());
    }

    private Chicken createTestHenWithEggs(String code, int totalEggs, int damagedEggs) {
        Chicken hen = chickenRepository.save(Chicken.builder()
                .chickenCode(code)
                .name("Hen " + code)
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now(IST).minusDays(180))
                .build());

        BreedingPair pair = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("PAIR-" + code)
                .maleChicken(rooster)
                .femaleChicken(hen)
                .status(PairStatus.ACTIVE)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .startDate(LocalDate.now(IST).minusDays(20))
                .build());

        eggCollectionService.createEggCollectionFromPairing(pair);

        for (int i = 0; i < totalEggs; i++) {
            boolean isDamaged = i < damagedEggs;
            eggRecordRepository.save(EggRecord.builder()
                    .hen(hen)
                    .recordDate(LocalDate.now(IST).minusDays(totalEggs - i))
                    .numberOfEggs(1)
                    .damagedEggs(isDamaged ? 1 : 0)
                    .remarks("Egg " + (i + 1))
                    .build());
        }

        return hen;
    }

    @Test
    @DisplayName("TEST 1: total = 7, damaged = 0, undamaged = 7 -> naturalHatchingEligible = false")
    void test1_7Undamaged_NotEligible() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-01", 7, 0);
        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        EligibleHenResponse resp = responses.stream().filter(h -> h.getHenId().equals(hen.getId())).findFirst().orElseThrow();

        assertThat(resp.getUndamagedEggCount()).isEqualTo(7);
        assertThat(resp.getNaturalHatchingRecommended()).isFalse();
    }

    @Test
    @DisplayName("TEST 2: total = 8, damaged = 0, undamaged = 8 -> naturalHatchingEligible = true")
    void test2_8Undamaged_Eligible() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-02", 8, 0);
        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        EligibleHenResponse resp = responses.stream().filter(h -> h.getHenId().equals(hen.getId())).findFirst().orElseThrow();

        assertThat(resp.getUndamagedEggCount()).isEqualTo(8);
        assertThat(resp.getNaturalHatchingRecommended()).isTrue();
    }

    @Test
    @DisplayName("TEST 3: total = 9, damaged = 1, undamaged = 8 -> naturalHatchingEligible = true")
    void test3_9Total1Damaged8Undamaged_Eligible() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-03", 9, 1);
        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        EligibleHenResponse resp = responses.stream().filter(h -> h.getHenId().equals(hen.getId())).findFirst().orElseThrow();

        assertThat(resp.getUndamagedEggCount()).isEqualTo(8);
        assertThat(resp.getNaturalHatchingRecommended()).isTrue();
    }

    @Test
    @DisplayName("TEST 4: total = 10, damaged = 1, undamaged = 9 -> naturalHatchingEligible = true")
    void test4_10Total1Damaged9Undamaged_Eligible() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-04", 10, 1);
        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        EligibleHenResponse resp = responses.stream().filter(h -> h.getHenId().equals(hen.getId())).findFirst().orElseThrow();

        assertThat(resp.getUndamagedEggCount()).isEqualTo(9);
        assertThat(resp.getNaturalHatchingRecommended()).isTrue();
    }

    @Test
    @DisplayName("TEST 5: total = 11, damaged = 1, undamaged = 10 -> naturalHatchingEligible = true")
    void test5_11Total1Damaged10Undamaged_Eligible() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-05", 11, 1);
        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        EligibleHenResponse resp = responses.stream().filter(h -> h.getHenId().equals(hen.getId())).findFirst().orElseThrow();

        assertThat(resp.getUndamagedEggCount()).isEqualTo(10);
        assertThat(resp.getNaturalHatchingRecommended()).isTrue();
    }

    @Test
    @DisplayName("TEST 6: total = 10, damaged = 3, undamaged = 7 -> naturalHatchingEligible = false")
    void test6_10Total3Damaged7Undamaged_NotEligible() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-06", 10, 3);
        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        EligibleHenResponse resp = responses.stream().filter(h -> h.getHenId().equals(hen.getId())).findFirst().orElseThrow();

        assertThat(resp.getUndamagedEggCount()).isEqualTo(7);
        assertThat(resp.getNaturalHatchingRecommended()).isFalse();
    }

    @Test
    @DisplayName("TEST 7: Eligible hen with no active hatching -> ACTIVE_EGG_COLLECTION & naturalHatchingRecommended = true")
    void test7_EligibleHenNoActiveHatching() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-07", 10, 1);
        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        EligibleHenResponse resp = responses.stream().filter(h -> h.getHenId().equals(hen.getId())).findFirst().orElseThrow();

        assertThat(resp.getLifecycleState()).isEqualTo("ACTIVE_EGG_COLLECTION");
        assertThat(resp.getNaturalHatchingRecommended()).isTrue();
    }

    @Test
    @DisplayName("TEST 8: Eligible hen after starting hatching -> Immediately leaves Egg Collection")
    void test8_EligibleHenWithActiveHatching() {
        Chicken hen = createTestHenWithEggs("CHK-TEST-08", 10, 1);
        hatchingService.startNaturalHatchingWorkflow(StartNaturalHatchingRequest.builder()
                .henId(hen.getId())
                .eggsKeptForHatching(8)
                .build());

        List<EligibleHenResponse> responses = eggCollectionService.getEligibleLayingHens();
        assertThat(responses).noneMatch(h -> h.getHenId().equals(hen.getId()));
    }
}
