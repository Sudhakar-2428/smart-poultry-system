package com.poultry.backend.service;

import com.poultry.backend.dto.ChickGrowthDTOs;
import com.poultry.backend.dto.ChickRegistrationDTOs;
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
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ChickGrowthBroodingModuleTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Autowired
    private ChickGrowthService chickGrowthService;

    @Autowired
    private ChickRegistrationService chickRegistrationService;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    private Chicken motherHenA;
    private Chicken motherHenB;
    private Chicken fosterHen;

    @BeforeEach
    void setUp() {
        LocalDate today = LocalDate.now(IST);

        // Mother Hen A (CHK-000213)
        motherHenA = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .name("Mother Hen 213")
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(today.minusYears(1))
                .build());

        // Mother Hen B (CHK-000214)
        motherHenB = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000214")
                .name("Mother Hen 214")
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.ASEEL)
                .dateOfBirth(today.minusYears(1))
                .build());

        // Foster Hen (CHK-000300)
        fosterHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000300")
                .name("Foster Hen 300")
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(today.minusYears(1))
                .build());
    }

    @Test
    @DisplayName("Requirement 1, 2, 3 & 9: Backend-driven overview metrics and exact age cohorts")
    void testChickGrowthOverview_BackendDrivenMetricsAndCohorts() {
        LocalDate today = LocalDate.now(IST);

        // Chick 1 under Hen A: 10 days old (Cohort: 0-30), WITH_MOTHER, PENDING gender
        chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-01")
                .name("Chick 1")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("WITH_MOTHER")
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(10))
                .build());

        // Chick 2 under Hen A: 45 days old (Cohort: 30-60), SEPARATED, PENDING gender
        chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-02")
                .name("Chick 2")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("SEPARATED")
                .separationDate(today.minusDays(10))
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(45))
                .build());

        // Chick 3 under Hen A: 75 days old (Cohort: 60-90, 70-90 Maturity Indication), SEPARATED, IDENTIFIED MALE
        chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-03")
                .name("Chick 3")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.MALE)
                .genderStatus("IDENTIFIED")
                .chickStatus("SEPARATED")
                .separationDate(today.minusDays(40))
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(75))
                .build());

        // Chick 4 under Hen B: 100 days old (Cohort: 90-120), SEPARATED, PENDING gender
        chickenRepository.save(Chicken.builder()
                .chickenCode("214-01-26-01")
                .name("Chick 4")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.ASEEL)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("SEPARATED")
                .separationDate(today.minusDays(65))
                .motherId(motherHenB.getId())
                .dateOfBirth(today.minusDays(100))
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        assertNotNull(overview);
        assertNotNull(overview.getStats());

        ChickGrowthDTOs.ChickGrowthDashboardStats stats = overview.getStats();
        assertEquals(4L, stats.getTotalChicks(), "Total active growing chicks should be 4");
        assertEquals(1L, stats.getChicksWithHen(), "Chicks with mother should be 1 (only Chick 1)");
        assertEquals(4L, stats.getTotalGrowing(), "Total growing should be 4");
        assertEquals(1L, stats.getAge0To30Days(), "0-30 cohort should be 1 (Chick 1, 10d)");
        assertEquals(1L, stats.getAge30To60Days(), "30-60 cohort should be 1 (Chick 2, 45d)");
        assertEquals(1L, stats.getAge60To90Days(), "60-90 cohort should be 1 (Chick 3, 75d)");
        assertEquals(1L, stats.getAge90To120Days(), "90-120 cohort should be 1 (Chick 4, 100d)");
        assertEquals(2L, stats.getReadyForGenderId(), "Ready for Gender ID should be 2 (Chick 2 and Chick 4: separated & pending)");
    }

    @Test
    @DisplayName("Requirement 1 & 12: Mother Hen group view partitions chicks cleanly by biological motherId")
    void testMotherHenGrouping_IsolationAndPreservedLineage() {
        LocalDate today = LocalDate.now(IST);

        // Hen A has 2 chicks
        chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-01")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .chickStatus("WITH_MOTHER")
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(20))
                .build());
        chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-02")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .chickStatus("SEPARATED")
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(40))
                .build());

        // Hen B has 1 chick
        chickenRepository.save(Chicken.builder()
                .chickenCode("214-01-26-01")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.ASEEL)
                .gender(Gender.UNKNOWN)
                .chickStatus("WITH_MOTHER")
                .motherId(motherHenB.getId())
                .dateOfBirth(today.minusDays(15))
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        List<ChickGrowthDTOs.MotherHenGroupDTO> groups = overview.getMotherGroups();

        assertEquals(2, groups.size(), "Should have 2 mother hen brood groups");

        ChickGrowthDTOs.MotherHenGroupDTO groupA = groups.stream()
                .filter(g -> g.getHenId().equals(motherHenA.getId())).findFirst().orElseThrow();
        assertEquals("CHK-000213", groupA.getHenCode());
        assertEquals("Mother Hen 213", groupA.getHenName());
        assertEquals(2, groupA.getTotalChicks());
        assertEquals(1, groupA.getChicksWithHen());
        assertEquals(1, groupA.getSeparatedChicks());
        assertEquals(2, groupA.getChicks().size());
        assertTrue(groupA.getChicks().stream().allMatch(c -> c.getMotherId().equals(motherHenA.getId())));

        ChickGrowthDTOs.MotherHenGroupDTO groupB = groups.stream()
                .filter(g -> g.getHenId().equals(motherHenB.getId())).findFirst().orElseThrow();
        assertEquals("CHK-000214", groupB.getHenCode());
        assertEquals(1, groupB.getTotalChicks());
        assertEquals(1, groupB.getChicksWithHen());
        assertEquals(0, groupB.getSeparatedChicks());
        assertEquals(1, groupB.getChicks().size());

        // Verify getChicksForMotherHen endpoint method
        ChickGrowthDTOs.MotherHenGroupDTO singleFetchA = chickGrowthService.getChicksForMotherHen(motherHenA.getId());
        assertEquals(2, singleFetchA.getTotalChicks());
    }

    @Test
    @DisplayName("Requirement 10: Foster Hen transfer displays both biological mother and foster hen without altering motherId")
    void testFosterHenDisplay_BothBiologicalAndFosterPreserved() {
        LocalDate today = LocalDate.now(IST);

        // Chick transferred from Mother A to Foster Hen
        Chicken chick = chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-01")
                .name("Transferred Chick")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("WITH_FOSTER_HEN")
                .motherId(motherHenA.getId()) // Permanent biological mother
                .currentFosterHenId(fosterHen.getId()) // Foster Hen
                .transferDate(today.minusDays(5))
                .transferTime(today.minusDays(5).atTime(10, 30))
                .transferReason("Mother hen had few chicks; fostered to larger brood")
                .transferredBy("Worker John")
                .dateOfBirth(today.minusDays(40))
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        ChickGrowthDTOs.GrowingChickDTO chickDTO = overview.getAllGrowingChicks().stream()
                .filter(c -> c.getId().equals(chick.getId())).findFirst().orElseThrow();

        assertEquals(motherHenA.getId(), chickDTO.getMotherId(), "Permanent biological motherId must remain Hen A");
        assertEquals("CHK-000213", chickDTO.getMotherCode());
        assertEquals(fosterHen.getId(), chickDTO.getCurrentFosterHenId(), "Current foster hen ID must be Foster Hen 300");
        assertEquals("CHK-000300", chickDTO.getCurrentFosterHenCode());
        assertEquals("WITH_FOSTER_HEN", chickDTO.getChickStatus());
        assertEquals(today.minusDays(5), chickDTO.getTransferDate());
        assertEquals("Worker John", chickDTO.getTransferredBy());
    }

    @Test
    @DisplayName("Requirement 11: 70–90 day maturity indication is computed for eligible chicks without changing gender or converting to adult")
    void test70To90DayMaturityIndication() {
        LocalDate today = LocalDate.now(IST);

        // 75-day old chick
        Chicken chick75d = chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-01")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("SEPARATED")
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(75))
                .build());

        // 25-day old chick
        Chicken chick25d = chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-02")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("WITH_MOTHER")
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(25))
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();

        ChickGrowthDTOs.GrowingChickDTO dto75 = overview.getAllGrowingChicks().stream()
                .filter(c -> c.getId().equals(chick75d.getId())).findFirst().orElseThrow();
        assertTrue(dto75.getHasMaturityIndication(), "75-day chick must have maturity indication");
        assertEquals("Advanced Growing / Maturity Preparation", dto75.getMaturityIndicationText());
        assertEquals(ChickenCategory.CHICK.name(), chick75d.getCategory().name(), "Category must remain CHICK");

        ChickGrowthDTOs.GrowingChickDTO dto25 = overview.getAllGrowingChicks().stream()
                .filter(c -> c.getId().equals(chick25d.getId())).findFirst().orElseThrow();
        assertFalse(dto25.getHasMaturityIndication(), "25-day chick must NOT have maturity indication");
        assertNull(dto25.getMaturityIndicationText());
    }

    @Test
    @DisplayName("Requirement 5, 6 & 7: Module 4 Gender Identification integration updates gender and pending count without creating duplicate chickens")
    void testGenderIdentification_PreservesChickenRecordAndRegistrationId() {
        LocalDate today = LocalDate.now(IST);

        Chicken chick = chickenRepository.save(Chicken.builder()
                .chickenCode("213-01-26-01")
                .name("Separated Chick")
                .category(ChickenCategory.CHICK)
                .status(ChickenStatus.GROWING)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("SEPARATED")
                .separationDate(today.minusDays(5))
                .motherId(motherHenA.getId())
                .dateOfBirth(today.minusDays(40))
                .build());

        // Overview shows 1 ready for gender ID
        ChickGrowthDTOs.ChickGrowthOverviewResponse overviewBefore = chickGrowthService.getChickGrowthOverview();
        assertEquals(1L, overviewBefore.getStats().getReadyForGenderId());

        // Perform Module 4 Gender Identification
        ChickRegistrationDTOs.IdentifyChickGenderRequest request = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(chick.getId())
                .gender(Gender.FEMALE)
                .reason("Worker identified female traits")
                .build();

        ChickRegistrationDTOs.IdentifyChickGenderResponse response = chickRegistrationService.identifyGender(request, "Worker");
        assertNotNull(response);
        assertEquals("213-01-26-01", response.getChickenCode(), "Registration ID must remain 213-01-26-01");
        assertEquals(Gender.FEMALE, response.getGender());
        assertEquals("IDENTIFIED", response.getGenderStatus());

        // Verify chicken record preserved in DB
        Chicken updated = chickenRepository.findById(chick.getId()).orElseThrow();
        assertEquals(chick.getId(), updated.getId(), "Same chicken record must be updated");
        assertEquals("213-01-26-01", updated.getChickenCode(), "Registration ID must NOT change");
        assertEquals(motherHenA.getId(), updated.getMotherId(), "Mother ID must be preserved");
        assertEquals(Gender.FEMALE, updated.getGender());
        assertEquals("IDENTIFIED", updated.getGenderStatus());

        // Overview now shows 0 ready for gender ID
        ChickGrowthDTOs.ChickGrowthOverviewResponse overviewAfter = chickGrowthService.getChickGrowthOverview();
        assertEquals(0L, overviewAfter.getStats().getReadyForGenderId(), "Pending gender count must decrement to 0");
    }
}
