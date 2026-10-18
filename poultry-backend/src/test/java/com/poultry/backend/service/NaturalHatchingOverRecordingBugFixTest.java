package com.poultry.backend.service;

import com.poultry.backend.dto.NaturalHatchingDTOs.RecordChicksBornRequest;
import com.poultry.backend.dto.IncubatorResponse;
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
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class NaturalHatchingOverRecordingBugFixTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private HatchResultRepository hatchResultRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private HatchingService hatchingService;

    private IncubatorBatch batchA;
    private IncubatorBatch batchB;
    private HatchResult unrelatedHatchResult;

    @BeforeEach
    void setup() {
        // Create Mother Hen
        Chicken motherHen1 = Chicken.builder()
                .chickenCode("CHK-000001")
                .name("Mother Hen A")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .breed(Breed.COUNTRY_CHICKEN)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now(IST).minusMonths(6))
                .chickStatus("ADULT")
                .build();
        chickenRepository.save(motherHen1);

        Chicken motherHen2 = Chicken.builder()
                .chickenCode("CHK-000002")
                .name("Mother Hen B")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .breed(Breed.COUNTRY_CHICKEN)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.now(IST).minusMonths(6))
                .chickStatus("ADULT")
                .build();
        chickenRepository.save(motherHen2);

        EggBatch eggBatch1 = EggBatch.builder()
                .batchCode("EB-000001")
                .batchDate(LocalDate.now(IST).minusDays(20))
                .totalEggs(9)
                .goodEggs(9)
                .brokenEggs(0)
                .damagedEggs(0)
                .crackedEggs(0)
                .doubleYolkEggs(0)
                .selectedForHatching(9)
                .selectedForSale(0)
                .selectedForHomeUse(0)
                .status(EggBatchStatus.INCUBATING)
                .build();
        eggBatchRepository.save(eggBatch1);

        // Batch A: 9 eggs
        batchA = IncubatorBatch.builder()
                .batchCode("HB-NAT-000001-01")
                .sourceHen(motherHen1)
                .eggBatch(eggBatch1)
                .eggsKeptForHatching(9)
                .startDate(LocalDate.now(IST).minusDays(20))
                .expectedHatchDate(LocalDate.now(IST).plusDays(1))
                .status(IncubatorStatus.ACTIVE)
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .build();
        incubatorBatchRepository.save(batchA);

        // Create 8 chicks for Batch A directly in repository
        // Simulating the exact scenario
        HatchResult hrA = HatchResult.builder()
                .incubatorBatch(batchA)
                .totalEggs(9)
                .fertileEggs(8)
                .hatchedChicks(8)
                .hatchPercentage(88.89)
                .deadEmbryos(0)
                .unhatchedEggs(1)
                .recordedDate(LocalDate.now(IST))
                .build();
        hatchResultRepository.save(hrA);

        for (int i = 1; i <= 8; i++) {
            Chicken chick = Chicken.builder()
                    .chickenCode("1-01-26-0" + i) // matching prefix
                    .category(ChickenCategory.CHICK)
                    .breed(Breed.COUNTRY_CHICKEN)
                    .status(ChickenStatus.ACTIVE)
                    .dateOfBirth(LocalDate.now(IST))
                    .gender(Gender.UNKNOWN)
                    .hatchResultId(hrA.getId())
                    .build();
            chickenRepository.save(chick);
        }

        EggBatch eggBatch2 = EggBatch.builder()
                .batchCode("EB-000002")
                .batchDate(LocalDate.now(IST).minusDays(20))
                .totalEggs(10)
                .goodEggs(10)
                .brokenEggs(0)
                .damagedEggs(0)
                .crackedEggs(0)
                .doubleYolkEggs(0)
                .selectedForHatching(10)
                .selectedForSale(0)
                .selectedForHomeUse(0)
                .status(EggBatchStatus.INCUBATING)
                .build();
        eggBatchRepository.save(eggBatch2);

        // Batch B: 10 eggs
        batchB = IncubatorBatch.builder()
                .batchCode("HB-NAT-000002-01")
                .sourceHen(motherHen2)
                .eggBatch(eggBatch2)
                .eggsKeptForHatching(10)
                .startDate(LocalDate.now(IST).minusDays(20))
                .expectedHatchDate(LocalDate.now(IST).plusDays(1))
                .status(IncubatorStatus.ACTIVE)
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .build();
        incubatorBatchRepository.save(batchB);

        EggBatch eggBatch3 = EggBatch.builder()
                .batchCode("EB-000003")
                .batchDate(LocalDate.now(IST).minusDays(20))
                .totalEggs(10)
                .goodEggs(10)
                .brokenEggs(0)
                .damagedEggs(0)
                .crackedEggs(0)
                .doubleYolkEggs(0)
                .selectedForHatching(10)
                .selectedForSale(0)
                .selectedForHomeUse(0)
                .status(EggBatchStatus.INCUBATING)
                .build();
        eggBatchRepository.save(eggBatch3);

        IncubatorBatch batchC = IncubatorBatch.builder()
                .batchCode("HB-NAT-000003-01")
                .sourceHen(motherHen2)
                .eggBatch(eggBatch3)
                .eggsKeptForHatching(10)
                .startDate(LocalDate.now(IST).minusDays(20))
                .expectedHatchDate(LocalDate.now(IST).plusDays(1))
                .status(IncubatorStatus.ACTIVE)
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .build();
        incubatorBatchRepository.save(batchC);

        // Create an unrelated hatch result and chicks to simulate the bug
        unrelatedHatchResult = HatchResult.builder()
                .incubatorBatch(batchC)
                .totalEggs(10)
                .fertileEggs(8)
                .hatchedChicks(3)
                .hatchPercentage(30.0)
                .deadEmbryos(0)
                .unhatchedEggs(7)
                .recordedDate(LocalDate.now(IST))
                .build();
        hatchResultRepository.save(unrelatedHatchResult);

        for (int i = 1; i <= 3; i++) {
            Chicken phantomChick = Chicken.builder()
                    .chickenCode("99-01-26-0" + i)
                    .category(ChickenCategory.CHICK)
                    .breed(Breed.COUNTRY_CHICKEN)
                    .status(ChickenStatus.ACTIVE)
                    .dateOfBirth(LocalDate.now(IST))
                    .gender(Gender.UNKNOWN)
                    .hatchResultId(unrelatedHatchResult.getId())
                    .build();
            chickenRepository.save(phantomChick);
        }
    }

    @Test
    @DisplayName("Verify Cross-Batch Chick Count Bug is Fixed")
    void testCrossBatchChickCount() {
        // Fetch IncubatorResponse for Batch A
        // It has exactly 8 legitimate chicks and 3 phantom chicks in the DB
        // The count should only be 8
        var responseA = hatchingService.getIncubatorById(batchA.getId());
        assertThat(responseA.getChicksBornCount()).isEqualTo(8);

        // Fetch IncubatorResponse for Batch B
        // It has exactly 0 legitimate chicks and 3 phantom chicks in the DB
        // The count should be 0
        var responseB = hatchingService.getIncubatorById(batchB.getId());
        assertThat(responseB.getChicksBornCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("Verify Over-Recording Prevention - Validation Error")
    void testOverRecordingValidation() {
        // Batch A has 9 eggs and 8 existing chicks.
        // Request to record 2 more chicks should be rejected.
        RecordChicksBornRequest request = new RecordChicksBornRequest();
        request.setCount(2);

        assertThatThrownBy(() -> hatchingService.recordChicksBorn(batchA.getId(), request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Cannot record 2 chicks. Only 1 egg remains unrecorded.");

        // Verify count remains 8
        var responseA = hatchingService.getIncubatorById(batchA.getId());
        assertThat(responseA.getChicksBornCount()).isEqualTo(8);
    }

    @Test
    @DisplayName("Verify Recording Allowed Within Limit")
    void testRecordingAllowedWithinLimit() {
        // Batch A has 9 eggs and 8 existing chicks.
        // Request to record 1 more chick should be successful.
        RecordChicksBornRequest request = new RecordChicksBornRequest();
        request.setCount(1);

        hatchingService.recordChicksBorn(batchA.getId(), request);

        // Verify count increases to 9
        var responseA = hatchingService.getIncubatorById(batchA.getId());
        assertThat(responseA.getChicksBornCount()).isEqualTo(9);

        // Verify trying to record even 1 more chick now fails
        RecordChicksBornRequest request2 = new RecordChicksBornRequest();
        request2.setCount(1);
        assertThatThrownBy(() -> hatchingService.recordChicksBorn(batchA.getId(), request2))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Cannot record 1 chicks. All 9 eggs have already been recorded.");
    }
}
