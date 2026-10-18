package com.poultry.backend.service;

import com.poultry.backend.dto.ChickGrowthDTOs;
import com.poultry.backend.dto.ChickRegistrationDTOs;
import com.poultry.backend.dto.ChickenDashboardStatsResponse;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.ChickenRepository;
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
    private ChickGrowthService chickGrowthService;

    @Autowired
    private PoultryLifecycleService poultryLifecycleService;

    @Autowired
    private ChickLifecycleNotificationService notificationService;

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
                .lifecycleStage(HenLifecycleStage.CHICK_GROWTH)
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

    // =========================================================================
    // 14 REQUIRED BUSINESS-RULE TEST SCENARIOS
    // =========================================================================

    @Test
    @DisplayName("TEST 1: 8-day-old chick -> WITH_MOTHER, NOT SEPARATED, separation disabled/rejected")
    void test1_EightDayOldChick_WithMother_NotSeparated() {
        Chicken chick8 = chickenRepository.save(Chicken.builder()
                .chickenCode("6-01-26-01")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .category(ChickenCategory.CHICK)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(8))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        ChickGrowthDTOs.GrowingChickDTO found = overview.getAllGrowingChicks().stream()
                .filter(c -> c.getId().equals(chick8.getId()))
                .findFirst().orElseThrow();

        assertEquals("WITH_MOTHER", found.getChickStatus());
        assertFalse(found.getIsSeparated());
        assertNull(found.getSeparationDate());
        assertFalse(found.getIsReadyForSeparation());

        // Separation attempt must be rejected
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick8.getId()))
                .build();
        assertThrows(ValidationException.class, () -> chickRegistrationService.separateChicks(req, "tester"));
    }

    @Test
    @DisplayName("TEST 2: 34-day-old chick -> WITH_MOTHER, NOT SEPARATED, separation disabled/rejected")
    void test2_ThirtyFourDayOldChick_WithMother_NotSeparated() {
        Chicken chick34 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-34")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .category(ChickenCategory.CHICK)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(34))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        ChickGrowthDTOs.GrowingChickDTO found = overview.getAllGrowingChicks().stream()
                .filter(c -> c.getId().equals(chick34.getId()))
                .findFirst().orElseThrow();

        assertEquals("WITH_MOTHER", found.getChickStatus());
        assertFalse(found.getIsSeparated());
        assertFalse(found.getIsReadyForSeparation());

        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick34.getId()))
                .build();
        assertThrows(ValidationException.class, () -> chickRegistrationService.separateChicks(req, "tester"));
    }

    @Test
    @DisplayName("TEST 3: 35-day-old chick -> WITH_MOTHER, NOT SEPARATED, separation eligible, separation button enabled")
    void test3_ThirtyFiveDayOldChick_EligibleForSeparation_StillWithMother() {
        Chicken chick35 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-35")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .category(ChickenCategory.CHICK)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(35))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        ChickGrowthDTOs.GrowingChickDTO found = overview.getAllGrowingChicks().stream()
                .filter(c -> c.getId().equals(chick35.getId()))
                .findFirst().orElseThrow();

        assertEquals("WITH_MOTHER", found.getChickStatus());
        assertFalse(found.getIsSeparated());
        assertNull(found.getSeparationDate());
        assertTrue(found.getIsReadyForSeparation()); // eligible, but NOT separated!
    }

    @Test
    @DisplayName("TEST 4: 35-day-old chick with no user action -> Still WITH_MOTHER")
    void test4_ThirtyFiveDayOldChick_NoUserAction_StaysWithMother() {
        // chick1 was born 36 days ago, no user separation action taken
        Chicken reloaded = chickenRepository.findById(chick1.getId()).orElseThrow();
        assertEquals("WITH_MOTHER", reloaded.getChickStatus());
        assertNull(reloaded.getSeparationDate());
        assertFalse("SEPARATED".equalsIgnoreCase(reloaded.getChickStatus()));
    }

    @Test
    @DisplayName("TEST 5: Page refresh at day 35 -> Still WITH_MOTHER")
    void test5_PageRefreshAtDay35_StaysWithMother() {
        // Repeatedly fetch overview simulating multiple page reloads
        for (int i = 0; i < 3; i++) {
            ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
            ChickGrowthDTOs.GrowingChickDTO found = overview.getAllGrowingChicks().stream()
                    .filter(c -> c.getId().equals(chick1.getId()))
                    .findFirst().orElseThrow();

            assertEquals("WITH_MOTHER", found.getChickStatus());
            assertFalse(found.getIsSeparated());
            assertNull(found.getSeparationDate());
        }
    }

    @Test
    @DisplayName("TEST 6: Lifecycle reconciliation at day 35+ -> Still WITH_MOTHER")
    void test6_LifecycleReconciliationAtDay35Plus_StaysWithMother() {
        // Run full system-wide lifecycle reconciliation
        poultryLifecycleService.syncAllHensLifecycleStage();

        Chicken reloadedChick = chickenRepository.findById(chick1.getId()).orElseThrow();
        assertEquals("WITH_MOTHER", reloadedChick.getChickStatus());
        assertNull(reloadedChick.getSeparationDate());

        // Mother hen must remain in CHICK_GROWTH
        Chicken reloadedMother = chickenRepository.findById(motherHen213.getId()).orElseThrow();
        assertEquals(HenLifecycleStage.CHICK_GROWTH, reloadedMother.getLifecycleStage());
    }

    @Test
    @DisplayName("TEST 7: Scheduled/background job at day 35+ -> Still WITH_MOTHER")
    void test7_ScheduledJobAtDay35Plus_StaysWithMother() {
        // Run background lifecycle notification evaluator
        notificationService.evaluateAllLifecycleNotifications();

        Chicken reloaded = chickenRepository.findById(chick1.getId()).orElseThrow();
        assertEquals("WITH_MOTHER", reloaded.getChickStatus());
        assertNull(reloaded.getSeparationDate());
    }

    @Test
    @DisplayName("TEST 8: User attempts separation at age 34 -> Backend rejects request")
    void test8_UserAttemptsSeparationAtAge34_Rejected() {
        Chicken young = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-YNG")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .category(ChickenCategory.CHICK)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(34))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .build());

        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(young.getId()))
                .build();

        ValidationException ex = assertThrows(ValidationException.class,
                () -> chickRegistrationService.separateChicks(req, "Worker"));
        assertTrue(ex.getMessage().contains("Separation becomes available from Day 35"));
    }

    @Test
    @DisplayName("TEST 9: User explicitly separates one chick at age >= 35 -> Only selected chick becomes SEPARATED")
    void test9_UserExplicitlySeparatesOneChick_OnlySelectedBecomesSeparated() {
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId()))
                .notes("Explicit separation")
                .build();

        ChickRegistrationDTOs.SeparateChicksResponse res = chickRegistrationService.separateChicks(req, "Worker");

        assertEquals(1, res.getSeparatedCount());
        assertEquals(2, res.getRemainingChicksWithHenCount());

        Chicken sepChick = chickenRepository.findById(chick1.getId()).orElseThrow();
        assertEquals("SEPARATED", sepChick.getChickStatus());
        assertNotNull(sepChick.getSeparationDate());
        assertEquals("Worker", sepChick.getSeparatedBy());

        // Other chicks must remain WITH_MOTHER
        Chicken unsep2 = chickenRepository.findById(chick2.getId()).orElseThrow();
        assertEquals("WITH_MOTHER", unsep2.getChickStatus());
        assertNull(unsep2.getSeparationDate());

        Chicken unsep3 = chickenRepository.findById(chick3.getId()).orElseThrow();
        assertEquals("WITH_MOTHER", unsep3.getChickStatus());
        assertNull(unsep3.getSeparationDate());
    }

    @Test
    @DisplayName("TEST 10: Partial separation -> Remaining chicks WITH_MOTHER, Mother remains CHICK_GROWTH")
    void test10_PartialSeparation_MotherRemainsInChickGrowth() {
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId(), chick2.getId()))
                .build();

        chickRegistrationService.separateChicks(req, "Worker");

        // Mother has 1 remaining chick (chick3)
        Chicken mother = chickenRepository.findById(motherHen213.getId()).orElseThrow();
        assertEquals(HenLifecycleStage.CHICK_GROWTH, mother.getLifecycleStage());
        assertNotEquals(HenLifecycleStage.AVAILABLE_FOR_PAIRING, mother.getLifecycleStage());

        // Overview still lists mother group
        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        boolean motherPresent = overview.getMotherGroups().stream()
                .anyMatch(g -> g.getHenId().equals(motherHen213.getId()) && g.getChicksWithHen() == 1);
        assertTrue(motherPresent);
    }

    @Test
    @DisplayName("TEST 11: Complete explicit separation -> All chicks SEPARATED, Mother becomes AVAILABLE_FOR_PAIRING")
    void test11_CompleteExplicitSeparation_MotherBecomesAvailableForPairing() {
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId(), chick2.getId(), chick3.getId()))
                .build();

        ChickRegistrationDTOs.SeparateChicksResponse res = chickRegistrationService.separateChicks(req, "Worker");

        assertEquals(3, res.getSeparatedCount());
        assertEquals(0, res.getRemainingChicksWithHenCount());

        Chicken mother = chickenRepository.findById(motherHen213.getId()).orElseThrow();
        assertEquals(HenLifecycleStage.AVAILABLE_FOR_PAIRING, mother.getLifecycleStage());
    }

    @Test
    @DisplayName("TEST 12: Refresh after complete separation -> Mother does not return to Chick Growth, Historical records remain available")
    void test12_RefreshAfterCompleteSeparation_MotherDoesNotReturnToChickGrowth() {
        // Complete separation
        ChickRegistrationDTOs.SeparateChicksRequest req = ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(motherHen213.getId())
                .chickIds(List.of(chick1.getId(), chick2.getId(), chick3.getId()))
                .build();
        chickRegistrationService.separateChicks(req, "Worker");

        // Sync lifecycle
        poultryLifecycleService.syncAllHensLifecycleStage();

        Chicken mother = chickenRepository.findById(motherHen213.getId()).orElseThrow();
        assertEquals(HenLifecycleStage.AVAILABLE_FOR_PAIRING, mother.getLifecycleStage());

        // Mother should not appear in active brooding mother groups (since chicksWithHen == 0)
        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        boolean motherInBroods = overview.getMotherGroups().stream()
                .anyMatch(g -> g.getHenId().equals(motherHen213.getId()));
        assertFalse(motherInBroods);

        // Historical chick records still exist and point to mother
        List<Chicken> chicksOfMother = chickenRepository.findByMotherId(motherHen213.getId());
        assertEquals(3, chicksOfMother.size());
        assertTrue(chicksOfMother.stream().allMatch(c -> "SEPARATED".equals(c.getChickStatus())));
    }

    @Test
    @DisplayName("TEST 13: CHK-000006 with unseparated chicks -> Visible under Mother Hens & Broods")
    void test13_MotherWithUnseparatedChicks_VisibleUnderMotherHensAndBroods() {
        Chicken hen6 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000006")
                .name("Mother Hen 6")
                .gender(Gender.FEMALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(180))
                .status(ChickenStatus.ACTIVE)
                .lifecycleStage(HenLifecycleStage.CHICK_GROWTH)
                .build());

        chickenRepository.save(Chicken.builder()
                .chickenCode("6-01-26-01")
                .motherId(hen6.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .category(ChickenCategory.CHICK)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(8))
                .chickStatus("WITH_MOTHER")
                .status(ChickenStatus.ACTIVE)
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        ChickGrowthDTOs.MotherHenGroupDTO group = overview.getMotherGroups().stream()
                .filter(g -> g.getHenId().equals(hen6.getId()))
                .findFirst().orElseThrow();

        assertEquals("CHK-000006", group.getHenCode());
        assertEquals(1, group.getTotalChicks());
        assertEquals(1, group.getChicksWithHen());
        assertEquals(0, group.getSeparatedChicks());
    }

    @Test
    @DisplayName("TEST 14: Incorrect stale separation data -> Age alone not proof of legitimate separation")
    void test14_IncorrectStaleSeparationData_AgeAloneNotProofOfSeparation() {
        // A chick whose status is WITH_MOTHER and reached Day 40 must NOT be treated as separated
        Chicken day40Chick = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-40")
                .motherId(motherHen213.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.UNKNOWN)
                .category(ChickenCategory.CHICK)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(40))
                .chickStatus("WITH_MOTHER")
                .separationDate(null)
                .status(ChickenStatus.ACTIVE)
                .build());

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        ChickGrowthDTOs.GrowingChickDTO found = overview.getAllGrowingChicks().stream()
                .filter(c -> c.getId().equals(day40Chick.getId()))
                .findFirst().orElseThrow();

        // Must remain WITH_MOTHER and NOT separated!
        assertEquals("WITH_MOTHER", found.getChickStatus());
        assertFalse(found.getIsSeparated());
        assertNull(found.getSeparationDate());
        assertTrue(found.getIsReadyForSeparation());
    }
}
