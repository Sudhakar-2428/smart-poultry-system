package com.poultry.backend.service;

import com.poultry.backend.dto.ChickRegistrationDTOs;
import com.poultry.backend.dto.ChickenDashboardStatsResponse;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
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
class ChickSeparationModuleTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private ChickRegistrationService chickRegistrationService;

    @Autowired
    private ChickenService chickenService;

    @Autowired
    private ChickenRepository chickenRepository;

    private Chicken motherHen213;
    private Chicken chick1;
    private Chicken chick2;
    private Chicken chick3;

    @BeforeEach
    void setUp() {
        motherHen213 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .name("Mother Hen 213")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(200))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        // Create 3 chicks born 36 days ago for mother 213 (Day 36 >= 35)
        chick1 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-01")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        chick2 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-02")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        chick3 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-03")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());
    }

    @Test
    void test1_2_3_NewlyBornChickStartsWithMother_AndExcludedFromMainFlockCount() {
        assertEquals("WITH_MOTHER", chick1.getChickStatus());

        ChickenDashboardStatsResponse stats = chickenService.getDashboardStats();
        // Mother Hen is counted, but 3 unseparated chicks are excluded
        assertEquals(1, stats.getTotalChickens());
        assertEquals(3, stats.getChicksWithHen());
    }

    @Test
    void test4_ChickAgeCalculatedCorrectlyInIST() {
        ChickRegistrationDTOs.ChickWithHenSummaryDTO summary = chickRegistrationService.getChicksWithHenForMother(motherHen213.getId());

        assertEquals(3, summary.getTotalChicksWithHen());
        assertEquals(36, summary.getChicks().get(0).getAgeInDays());
        assertTrue(summary.getChicks().get(0).getIsEligibleForSeparation());
    }

    @Test
    void test5_SeparationUnavailableBeforeDay35() {
        // Create a young chick (20 days old)
        Chicken youngChick = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-04")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(20))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(youngChick.getId()))
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> chickRegistrationService.separateChicks(req, "Worker1"));
        assertTrue(ex.getMessage().contains("Separation becomes available from Day 35"));
    }

    @Test
    void test6_7_8_9_10_PartialSeparationWorks() {
        // Separate 2 out of 3 chicks (chick1 & chick2)
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId(), chick2.getId()))
                .notes("Separating 2 chicks on Day 36")
                .build();

        ChickRegistrationDTOs.SeparateChicksResponse res = chickRegistrationService.separateChicks(req, "Worker1");

        assertEquals(2, res.getSeparatedCount());
        assertEquals(1, res.getRemainingChicksWithHenCount());

        // Verify separated chick status
        Chicken reloaded1 = chickenRepository.findById(chick1.getId()).orElseThrow();
        assertEquals("SEPARATED", reloaded1.getChickStatus());
        assertNotNull(reloaded1.getSeparationDate());

        // Verify remaining chick status
        Chicken reloaded3 = chickenRepository.findById(chick3.getId()).orElseThrow();
        assertEquals("WITH_MOTHER", reloaded3.getChickStatus());
    }

    @Test
    void test11_12_13_MainChickenCountUpdatesOnSeparation() {
        // Before separation: Total = 1 (mother), ChicksWithHen = 3
        ChickenDashboardStatsResponse statsBefore = chickenService.getDashboardStats();
        assertEquals(1, statsBefore.getTotalChickens());
        assertEquals(3, statsBefore.getChicksWithHen());

        // Separate 2 chicks
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId(), chick2.getId()))
                .build();
        chickRegistrationService.separateChicks(req, "Worker1");

        // After separation: Total = 3 (mother + 2 separated chicks), ChicksWithHen = 1
        ChickenDashboardStatsResponse statsAfter = chickenService.getDashboardStats();
        assertEquals(3, statsAfter.getTotalChickens());
        assertEquals(1, statsAfter.getChicksWithHen());
    }

    @Test
    void test14_DuplicateSeparationPrevented() {
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId()))
                .build();

        // First separation succeeds
        chickRegistrationService.separateChicks(req, "Worker1");

        // Second separation attempt throws ValidationException
        ValidationException ex = assertThrows(ValidationException.class, () -> chickRegistrationService.separateChicks(req, "Worker1"));
        assertTrue(ex.getMessage().contains("has already been separated"));
    }

    @Test
    void test15_16_17_SeparationDetailsAndMotherRelationshipPreserved() {
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId()))
                .separationDate(LocalDate.now(IST_ZONE))
                .build();

        chickRegistrationService.separateChicks(req, "Worker1");

        Chicken reloaded = chickenRepository.findById(chick1.getId()).orElseThrow();

        // Verify Registration ID remains unchanged
        assertEquals("213-02-26-01", reloaded.getChickenCode());
        // Verify mother relationship preserved
        assertEquals(motherHen213.getId(), reloaded.getMotherId());
        // Verify separation audit data
        assertEquals(LocalDate.now(IST_ZONE), reloaded.getSeparationDate());
        assertEquals("Worker1", reloaded.getSeparatedBy());
    }

    @Test
    void test18_19_StatePreservedOnReload() {
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId()))
                .build();

        chickRegistrationService.separateChicks(req, "Worker1");

        // Query status from DB again
        ChickRegistrationDTOs.ChickWithHenSummaryDTO summary = chickRegistrationService.getChicksWithHenForMother(motherHen213.getId());

        assertEquals(2, summary.getTotalChicksWithHen()); // chick2 and chick3 remain
    }
}
