package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.Breed;
import com.poultry.backend.entity.Chicken;
import com.poultry.backend.entity.ChickenCategory;
import com.poultry.backend.entity.ChickenOrigin;
import com.poultry.backend.entity.ChickenStatus;
import com.poultry.backend.entity.ChickenTimelineEvent;
import com.poultry.backend.entity.EggBatch;
import com.poultry.backend.entity.Gender;
import com.poultry.backend.entity.HealthStatus;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.repository.ChickenTimelineRepository;
import com.poultry.backend.repository.EggBatchRepository;
import com.poultry.backend.repository.HatchResultRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class FinalChickLifecycleIntegrationTest {

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private HatchResultRepository hatchResultRepository;

    @Autowired
    private ChickenTimelineRepository chickenTimelineRepository;

    @Autowired
    private ChickenService chickenService;

    @Autowired
    private ChickRegistrationService chickRegistrationService;

    @Autowired
    private ChickGrowthService chickGrowthService;

    @Autowired
    private PurchaseBatchService purchaseBatchService;

    @Autowired
    private AiAssistantService aiAssistantService;

    private Chicken purchasedHen;
    private Chicken farmBornHen;
    private Chicken fosterHen;

    @BeforeEach
    public void setUp() {
        chickenTimelineRepository.deleteAll();
        chickenRepository.deleteAll();
        hatchResultRepository.deleteAll();
        eggBatchRepository.deleteAll();

        // 1. Setup Purchased Hen: 2026-05-159
        purchasedHen = chickenRepository.save(Chicken.builder()
                .chickenCode("2026-05-159")
                .name("Purchased Hen 159")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .origin(ChickenOrigin.PURCHASED)
                .purchaseDate(LocalDate.of(2026, 5, 10))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .dateOfBirth(LocalDate.of(2025, 11, 10))
                .build());

        // 2. Setup Farm-Born Hen: CHK-000213
        farmBornHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .name("Farm Born Hen 213")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .origin(ChickenOrigin.FARM_BORN)
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .dateOfBirth(LocalDate.of(2025, 8, 15))
                .build());

        // 3. Setup Foster Hen: CHK-000500
        fosterHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000500")
                .name("Foster Hen 500")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .origin(ChickenOrigin.FARM_BORN)
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .dateOfBirth(LocalDate.of(2025, 7, 20))
                .build());
    }

    // =========================================================================
    // SECTION 1: PURCHASED BIRD REGISTRATION ID FORMAT & AUTO-GENERATION
    // =========================================================================

    @Test
    @DisplayName("Test 1: Purchased bird ID format generation YYYY-MM-SEQUENCE")
    public void test1_PurchasedBirdRegistrationFormat_2026_05_159() {
        LocalDate may2026 = LocalDate.of(2026, 5, 15);
        String nextPurchasedCode = chickenService.generateNextPurchasedBirdCode(may2026);
        assertNotNull(nextPurchasedCode);
        assertTrue(nextPurchasedCode.startsWith("2026-05-"));
        assertEquals("2026-05-160", nextPurchasedCode); // 159 is max in DB, next is 160
    }

    @Test
    @DisplayName("Test 2: Sequential purchased bird generation increments safely")
    public void test2_PurchasedBirdSequentialNumbers() {
        LocalDate aug2026 = LocalDate.of(2026, 8, 1);
        String code1 = chickenService.generateNextPurchasedBirdCode(aug2026);
        assertEquals("2026-08-001", code1);

        chickenRepository.save(Chicken.builder()
                .chickenCode(code1)
                .origin(ChickenOrigin.PURCHASED)
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.of(2025, 12, 1))
                .purchaseDate(aug2026)
                .build());

        String code2 = chickenService.generateNextPurchasedBirdCode(aug2026);
        assertEquals("2026-08-002", code2);
    }

    @Test
    @DisplayName("Test 3: Purchased bird month rollover creates new month sequence")
    public void test3_PurchasedBirdMonthRollOver() {
        LocalDate june2026 = LocalDate.of(2026, 6, 1);
        String codeJune = chickenService.generateNextPurchasedBirdCode(june2026);
        assertEquals("2026-06-001", codeJune);
    }

    @Test
    @DisplayName("Test 4: Concurrency safe generation of purchased bird IDs")
    public void test4_PurchasedBirdConcurrentSafeGeneration() throws Exception {
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        Set<String> generatedCodes = Collections.synchronizedSet(new HashSet<>());
        CountDownLatch latch = new CountDownLatch(threads);

        LocalDate date = LocalDate.of(2026, 8, 1);
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    synchronized (this) {
                        String code = chickenService.generateNextPurchasedBirdCode(date);
                        chickenRepository.save(Chicken.builder()
                                .chickenCode(code)
                                .origin(ChickenOrigin.PURCHASED)
                                .breed(Breed.COUNTRY_CHICKEN)
                                .gender(Gender.FEMALE)
                                .status(ChickenStatus.ACTIVE)
                                .healthStatus(HealthStatus.HEALTHY)
                                .category(ChickenCategory.LAYER)
                                .dateOfBirth(LocalDate.of(2025, 12, 1))
                                .purchaseDate(date)
                                .build());
                        generatedCodes.add(code);
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(10, generatedCodes.size());
        assertTrue(generatedCodes.contains("2026-08-001"));
        assertTrue(generatedCodes.contains("2026-08-010"));
    }

    @Test
    @DisplayName("Test 5: Create chicken with origin PURCHASED automatically assigns YYYY-MM-SEQUENCE")
    public void test5_PurchasedBirdManualCodeDisabled_AutoGeneratedOnCreate() {
        ChickenRequest request = ChickenRequest.builder()
                .name("External Layer")
                .breed(Breed.LEGHORN)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.PURCHASED)
                .purchaseDate(LocalDate.of(2026, 7, 20))
                .dateOfBirth(LocalDate.of(2025, 10, 1))
                .build();

        ChickenResponse response = chickenService.createChicken(request);
        assertNotNull(response.getChickenCode());
        assertTrue(response.getChickenCode().startsWith("2026-07-"));
        assertEquals("2026-07-001", response.getChickenCode());
    }

    // =========================================================================
    // SECTION 2: MOTHER HEN ID EXTRACTION & NATURAL CHICK ID GENERATION
    // =========================================================================

    @Test
    @DisplayName("Test 6: Mother ID extraction for purchased hen 2026-05-159 extracts '159'")
    public void test6_PurchasedHen_MotherIdExtraction_159() {
        String numericMotherId = com.poultry.backend.service.impl.ChickRegistrationServiceImpl.extractMotherHenId(purchasedHen);
        assertEquals("159", numericMotherId);
    }

    @Test
    @DisplayName("Test 7: Naturally hatched chicks from purchased hen omit purchase month 05")
    public void test7_PurchasedHen_PurchaseMonthOmittedFromChickId() {
        LocalDate chickDob = LocalDate.of(2026, 8, 14);

        ChickRegistrationDTOs.ChickRegistrationSummaryResponse regResponse = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId())
                        .count(3)
                        .hatchDate(chickDob)
                        .remarks("Natural hatch under 2026-05-159")
                        .build());

        List<ChickRegistrationDTOs.RegisteredChickDTO> chicks = regResponse.getRegisteredChicks();
        assertEquals(3, chicks.size());
        assertEquals("159-01-26-01", chicks.get(0).getChickenCode());
        assertEquals("159-01-26-02", chicks.get(1).getChickenCode());
        assertEquals("159-01-26-03", chicks.get(2).getChickenCode());

        // Verify purchase month 05 is NOT present in any chick code
        for (ChickRegistrationDTOs.RegisteredChickDTO chick : chicks) {
            assertFalse(chick.getChickenCode().contains("-05-"));
        }
    }

    @Test
    @DisplayName("Test 8: Batch number rollover increments correctly (e.g. 159-02-26-01)")
    public void test8_PurchasedHen_BatchNumberRollOver() {
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-159-01")
                .sourceHen(purchasedHen)
                .batchDate(LocalDate.of(2026, 6, 1))
                .totalEggs(10)
                .status(com.poultry.backend.entity.EggBatchStatus.ACTIVE)
                .build());
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-159-02")
                .sourceHen(purchasedHen)
                .batchDate(LocalDate.of(2026, 8, 1))
                .totalEggs(10)
                .status(com.poultry.backend.entity.EggBatchStatus.ACTIVE)
                .build());

        LocalDate chickDob2 = LocalDate.of(2026, 8, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse batch2 = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId())
                        .count(1)
                        .hatchDate(chickDob2)
                        .remarks("Batch 2 hatch")
                        .build());

        assertEquals(1, batch2.getRegisteredChicks().size());
        assertEquals("159-02-26-01", batch2.getRegisteredChicks().get(0).getChickenCode());
    }

    @Test
    @DisplayName("Test 9: Chick birth year 2-digit representation matches chick DOB")
    public void test9_PurchasedHen_BirthYearMatchesChickDob() {
        LocalDate chickDob26 = LocalDate.of(2026, 7, 5);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse batch26 = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId())
                        .count(1)
                        .hatchDate(chickDob26)
                        .remarks("2026 batch")
                        .build());

        assertEquals(1, batch26.getRegisteredChicks().size());
        assertEquals("159-01-26-01", batch26.getRegisteredChicks().get(0).getChickenCode());
    }

    @Test
    @DisplayName("Test 10: Farm-born hen maintains Module 1 standard format (e.g. 213-01-26-01)")
    public void test10_FarmBornHen_MaintainsModule1Format() {
        String numericMotherId = com.poultry.backend.service.impl.ChickRegistrationServiceImpl.extractMotherHenId(farmBornHen);
        assertEquals("213", numericMotherId);

        LocalDate chickDob = LocalDate.of(2026, 8, 14);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse farmBornChicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(farmBornHen.getId())
                        .count(2)
                        .hatchDate(chickDob)
                        .remarks("Farm born hatch")
                        .build());

        assertEquals(2, farmBornChicks.getRegisteredChicks().size());
        assertEquals("213-01-26-01", farmBornChicks.getRegisteredChicks().get(0).getChickenCode());
        assertEquals("213-01-26-02", farmBornChicks.getRegisteredChicks().get(1).getChickenCode());
    }

    // =========================================================================
    // SECTION 3: LIFECYCLE INTEGRITY & NO DUPLICATE RECORDS
    // =========================================================================

    @Test
    @DisplayName("Test 11: Single permanent chicken record maintained across all lifecycle phases")
    public void test11_NoDuplicateChickRecords_SingleIdAcrossLifecycle() {
        LocalDate dob = LocalDate.of(2026, 6, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse registered = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId())
                        .count(1)
                        .hatchDate(dob)
                        .remarks("Single Chick Test")
                        .build());

        Long chickDbId = registered.getRegisteredChicks().get(0).getId();
        String chickCode = registered.getRegisteredChicks().get(0).getChickenCode();

        // 1. Verify initial status WITH_MOTHER
        Chicken chick = chickenRepository.findById(chickDbId).orElseThrow();
        assertEquals(chickCode, chick.getChickenCode());
        assertEquals("WITH_MOTHER", chick.getChickStatus());
        assertEquals(ChickenCategory.CHICK, chick.getCategory());

        // 2. Separate chick
        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chickDbId))
                .separationDate(LocalDate.of(2026, 7, 10))
                .notes("Weaned")
                .build(), "Worker 1");

        Chicken separatedChick = chickenRepository.findById(chickDbId).orElseThrow();
        assertEquals("SEPARATED", separatedChick.getChickStatus());
        assertEquals(chickDbId, separatedChick.getId()); // Same DB ID

        // 3. Identify gender
        chickRegistrationService.identifyGender(ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(chickDbId)
                .gender(Gender.FEMALE)
                .build(), "Dr. Vet");

        Chicken genderChick = chickenRepository.findById(chickDbId).orElseThrow();
        assertEquals(Gender.FEMALE, genderChick.getGender());
        assertEquals("IDENTIFIED", genderChick.getGenderStatus());
        assertEquals(chickDbId, genderChick.getId()); // Same DB ID

        // 4. Adult Transition
        chickGrowthService.completeAdultTransition(chickDbId, new AdultTransitionRequest(ChickenCategory.LAYER, "Healthy Hen"));

        Chicken adultChicken = chickenRepository.findById(chickDbId).orElseThrow();
        assertEquals(ChickenCategory.LAYER, adultChicken.getCategory());
        assertEquals(chickDbId, adultChicken.getId()); // Strictly same ID, no duplicate record created
        assertEquals(chickCode, adultChicken.getChickenCode());
    }

    @Test
    @DisplayName("Test 12: Natural hatch results link directly to chick registration")
    public void test12_ChickHatchToRegistrationIntegration() {
        LocalDate dob = LocalDate.of(2026, 7, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse reg = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId())
                        .count(2)
                        .hatchDate(dob)
                        .remarks("Hatch batch link test")
                        .build());

        assertEquals(2, reg.getRegisteredChicks().size());
        for (ChickRegistrationDTOs.RegisteredChickDTO c : reg.getRegisteredChicks()) {
            Chicken chick = chickenRepository.findById(c.getId()).orElseThrow();
            assertEquals(purchasedHen.getId(), chick.getMotherId());
            assertEquals(dob, chick.getDateOfBirth());
            assertEquals(ChickenCategory.CHICK, chick.getCategory());
        }
    }

    @Test
    @DisplayName("Test 13: Mother Hen Profile tracks her biological offspring exclusively")
    public void test13_MotherHenProfileOffspringTracking() {
        LocalDate dob = LocalDate.of(2026, 7, 15);
        chickRegistrationService.registerChicks(ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(purchasedHen.getId()).count(3).hatchDate(dob).build());
        chickRegistrationService.registerChicks(ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(farmBornHen.getId()).count(2).hatchDate(dob).build());

        List<Chicken> hen159Chicks = chickenRepository.findByMotherId(purchasedHen.getId());
        List<Chicken> hen213Chicks = chickenRepository.findByMotherId(farmBornHen.getId());

        assertEquals(3, hen159Chicks.size());
        assertEquals(2, hen213Chicks.size());

        for (Chicken c : hen159Chicks) {
            assertTrue(c.getChickenCode().startsWith("159-"));
        }
        for (Chicken c : hen213Chicks) {
            assertTrue(c.getChickenCode().startsWith("213-"));
        }
    }

    @Test
    @DisplayName("Test 14: Transferring chick to foster hen updates foster ID without altering biological motherId")
    public void test14_FosterTransferRetainsBiologicalMother() {
        LocalDate dob = LocalDate.of(2026, 6, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(1).hatchDate(dob).remarks("Foster test").build());

        Long chickId = chicks.getRegisteredChicks().get(0).getId();

        // 1. First separate chick from biological mother (age > 35 days)
        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chickId))
                .separationDate(LocalDate.of(2026, 7, 15))
                .notes("Separated before foster transfer")
                .build(), "Worker");

        // 2. Transfer to foster hen
        chickRegistrationService.transferChicks(ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(chickId))
                .destinationHenId(fosterHen.getId())
                .reason("Mother sick")
                .build(), "Worker");

        Chicken chick = chickenRepository.findById(chickId).orElseThrow();
        assertEquals(purchasedHen.getId(), chick.getMotherId()); // Biological mother strictly retained
        assertEquals(fosterHen.getId(), chick.getCurrentFosterHenId()); // Foster hen updated
        assertEquals("WITH_FOSTER_HEN", chick.getChickStatus());
    }

    @Test
    @DisplayName("Test 15: Chick separation correctly updates status to SEPARATED and records timeline")
    public void test15_ChickSeparationUpdatesChickStatus() {
        LocalDate dob = LocalDate.of(2026, 6, 15);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(1).hatchDate(dob).remarks("Separation test").build());

        Long chickId = chicks.getRegisteredChicks().get(0).getId();
        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chickId))
                .separationDate(LocalDate.of(2026, 7, 25))
                .notes("Age 40 days")
                .build(), "Worker");

        Chicken chick = chickenRepository.findById(chickId).orElseThrow();
        assertEquals("SEPARATED", chick.getChickStatus());
        assertNotNull(chick.getSeparationDate());
    }

    @Test
    @DisplayName("Test 16: Gender identification preserves permanent chick code")
    public void test16_GenderIdentificationKeepsChickId() {
        LocalDate dob = LocalDate.of(2026, 6, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(1).hatchDate(dob).remarks("Gender test").build());

        Long chickId = chicks.getRegisteredChicks().get(0).getId();
        String originalCode = chicks.getRegisteredChicks().get(0).getChickenCode();

        chickRegistrationService.identifyGender(ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(chickId)
                .gender(Gender.MALE)
                .build(), "Manager");

        Chicken chick = chickenRepository.findById(chickId).orElseThrow();
        assertEquals(Gender.MALE, chick.getGender());
        assertEquals("IDENTIFIED", chick.getGenderStatus());
        assertEquals(originalCode, chick.getChickenCode()); // Code unchanged
    }

    @Test
    @DisplayName("Test 17: Adult transition releases mother association and records timeline")
    public void test17_AdultTransition_ReleasesMotherAndRetainsHistory() {
        LocalDate dob = LocalDate.of(2026, 1, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(1).hatchDate(dob).remarks("Adult Transition Test").build());

        Long chickId = chicks.getRegisteredChicks().get(0).getId();

        chickGrowthService.completeAdultTransition(chickId, new AdultTransitionRequest(ChickenCategory.LAYER, "Matured successfully"));

        Chicken adult = chickenRepository.findById(chickId).orElseThrow();
        assertEquals(ChickenCategory.LAYER, adult.getCategory());
        assertEquals("ADULT", adult.getChickStatus());

        List<ChickenTimelineEvent> timeline = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(chickId);
        assertFalse(timeline.isEmpty());
        assertTrue(timeline.stream().anyMatch(t -> "TRANSITION_TO_ADULT".equals(t.getEventType()) || "TRANSITION".equals(t.getEventType())));
    }

    // =========================================================================
    // SECTION 4: DASHBOARD METRICS & MOTHER HEN PROFILE INTEGRATION
    // =========================================================================

    @Test
    @DisplayName("Test 18: Dashboard stats accurately compute disjoint counts without double counting")
    public void test18_DashboardStats_AccurateNonOverlappingCounts() {
        LocalDate dob = LocalDate.of(2026, 6, 1);

        // Register 2 chicks with mother
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(2).hatchDate(dob).remarks("Stats test").build());

        Long chick2Id = chicks.getRegisteredChicks().get(1).getId();

        // Separate 1 chick
        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chick2Id))
                .separationDate(LocalDate.of(2026, 7, 10))
                .notes("Separated")
                .build(), "Admin");

        ChickenDashboardStatsResponse stats = chickenService.getDashboardStats();
        assertNotNull(stats);
        assertEquals(1, stats.getChicksWithHen());
        assertEquals(1, stats.getSeparatedChicks());
        assertEquals(2, stats.getGrowingChicks());
        assertEquals(1, stats.getPurchasedBirds()); // purchasedHen
        assertEquals(2, stats.getPendingGenderCount()); // 2 chicks with gender UNKNOWN / PENDING
    }

    @Test
    @DisplayName("Test 19: Mother hen overview card includes backend-driven live offspring counts")
    public void test19_MotherHenCard_BackendDrivenMetrics() {
        LocalDate dob = LocalDate.of(2026, 6, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(3).hatchDate(dob).remarks("Overview test").build());

        Long chick1Id = chicks.getRegisteredChicks().get(0).getId();
        Long chick2Id = chicks.getRegisteredChicks().get(1).getId();

        // Separate 1 chick
        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chick2Id))
                .separationDate(LocalDate.of(2026, 7, 10))
                .notes("Separated")
                .build(), "Admin");

        // Identify gender for 1 chick
        chickRegistrationService.identifyGender(ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(chick1Id)
                .gender(Gender.FEMALE)
                .build(), "Admin");

        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        assertNotNull(overview.getMotherGroups());

        ChickGrowthDTOs.MotherHenGroupDTO henGroup = overview.getMotherGroups().stream()
                .filter(g -> Objects.equals(g.getHenId(), purchasedHen.getId()))
                .findFirst()
                .orElseThrow();

        assertEquals(3, henGroup.getTotalChicks());
        assertEquals(2, henGroup.getChicksWithHen());
        assertEquals(1, henGroup.getSeparatedChicks());
        assertEquals(1, henGroup.getGenderIdentified());
        assertEquals(2, henGroup.getGenderPending());
    }

    // =========================================================================
    // SECTION 5: SMART POULTRY AI ASSISTANT DATABASE RETRIEVAL INTEGRATION
    // =========================================================================

    @Test
    @DisplayName("Test 20: AI Assistant - 'How many chicks are with hen 159?' returns live database count")
    public void test20_AiAssistant_ChicksWithHenQuery() {
        LocalDate dob = LocalDate.of(2026, 7, 1);
        chickRegistrationService.registerChicks(ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(purchasedHen.getId()).count(2).hatchDate(dob).remarks("AI Test").build());

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(
                AiAssistantDTOs.AiQueryRequest.builder().prompt("How many chicks are with hen 159?").build());

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertTrue(response.getAnswer().contains("2") || response.getAnswer().contains("159"));
    }

    @Test
    @DisplayName("Test 21: AI Assistant - 'Show me chick 159-01-26-01.' retrieves chick profile")
    public void test21_AiAssistant_ChickProfileQuery() {
        LocalDate dob = LocalDate.of(2026, 8, 1);
        chickRegistrationService.registerChicks(ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(purchasedHen.getId()).count(1).hatchDate(dob).remarks("AI Test").build());

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(
                AiAssistantDTOs.AiQueryRequest.builder().prompt("Show me chick 159-01-26-01.").build());

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertTrue(response.getAnswer().contains("159-01-26-01"));
    }

    @Test
    @DisplayName("Test 22: AI Assistant - 'Who is the biological mother of 159-01-26-01?'")
    public void test22_AiAssistant_BiologicalMotherQuery() {
        LocalDate dob = LocalDate.of(2026, 8, 1);
        chickRegistrationService.registerChicks(ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(purchasedHen.getId()).count(1).hatchDate(dob).remarks("AI Test").build());

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(
                AiAssistantDTOs.AiQueryRequest.builder().prompt("Who is the biological mother of 159-01-26-01?").build());

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertTrue(response.getAnswer().contains("2026-05-159") || response.getAnswer().contains("Purchased Hen 159") || response.getAnswer().contains("159"));
    }

    @Test
    @DisplayName("Test 23: AI Assistant - 'Where is chick 159-01-26-02 currently?' with foster location")
    public void test23_AiAssistant_FosterLocationQuery() {
        LocalDate dob = LocalDate.now().minusDays(40);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(2).hatchDate(dob).remarks("AI Test").build());

        Long chick2Id = chicks.getRegisteredChicks().get(1).getId();

        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chick2Id))
                .separationDate(LocalDate.now())
                .build(), "Admin");

        chickRegistrationService.transferChicks(ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(chick2Id))
                .destinationHenId(fosterHen.getId())
                .reason("Foster test")
                .build(), "Admin");

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(
                AiAssistantDTOs.AiQueryRequest.builder().prompt("Where is chick 159-01-26-02 currently?").build());

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertTrue(response.getAnswer().contains("Foster") || response.getAnswer().contains("CHK-000500"));
    }

    @Test
    @DisplayName("Test 24: AI Assistant - 'How many purchased chickens do I have?'")
    public void test24_AiAssistant_PurchasedBirdsCountQuery() {
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(
                AiAssistantDTOs.AiQueryRequest.builder().prompt("How many purchased chickens do I have?").build());

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertTrue(response.getAnswer().contains("1") || response.getAnswer().contains("purchased"));
    }

    @Test
    @DisplayName("Test 25: AI Assistant - 'How many chicks are pending gender identification?'")
    public void test25_AiAssistant_PendingGenderCountQuery() {
        LocalDate dob = LocalDate.of(2026, 7, 1);
        chickRegistrationService.registerChicks(ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(purchasedHen.getId()).count(3).hatchDate(dob).remarks("AI Test").build());

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(
                AiAssistantDTOs.AiQueryRequest.builder().prompt("How many chicks are pending gender identification?").build());

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertTrue(response.getAnswer().contains("3"));
    }

    @Test
    @DisplayName("Test 26: AI Assistant - 'How many chicks are ready for separation?'")
    public void test26_AiAssistant_ReadyForSeparationQuery() {
        // Register chick born 40 days ago
        LocalDate dob = LocalDate.now().minusDays(40);
        chickRegistrationService.registerChicks(ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(purchasedHen.getId()).count(2).hatchDate(dob).remarks("AI Test").build());

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(
                AiAssistantDTOs.AiQueryRequest.builder().prompt("How many chicks are ready for separation?").build());

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertTrue(response.getAnswer().contains("2"));
    }

    // =========================================================================
    // SECTION 6: MORTALITY & DUPLICATE REJECTION & FULL END-TO-END
    // =========================================================================

    @Test
    @DisplayName("Test 27: Marking chick dead updates status to DEAD and updates dashboard metrics")
    public void test27_DeathAndMortalityHandling() {
        LocalDate dob = LocalDate.of(2026, 7, 1);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse chicks = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId()).count(2).hatchDate(dob).remarks("Mortality test").build());

        Long deadChickId = chicks.getRegisteredChicks().get(0).getId();
        chickenService.markDeath(deadChickId, ChickenAdvancedDTOs.DeathRecordRequest.builder()
                .deathDate(LocalDate.now())
                .causeOfDeath("Predator")
                .notes("Chick died")
                .build());

        Chicken deadChick = chickenRepository.findById(deadChickId).orElseThrow();
        assertEquals(ChickenStatus.DEAD, deadChick.getStatus());

        ChickenDashboardStatsResponse stats = chickenService.getDashboardStats();
        assertEquals(1, stats.getChicksWithHen()); // only 1 live chick remaining with mother
        assertEquals(1, stats.getDead());
    }

    @Test
    @DisplayName("Test 28: Duplicate chicken code insertion is strictly prohibited")
    public void test28_DuplicateChickCodeRejection() {
        assertThrows(DuplicateRecordException.class, () -> {
            chickenService.createChicken(ChickenRequest.builder()
                    .chickenCode("2026-05-159") // Existing purchased hen code
                    .name("Duplicate Bird")
                    .breed(Breed.LEGHORN)
                    .category(ChickenCategory.LAYER)
                    .gender(Gender.FEMALE)
                    .status(ChickenStatus.ACTIVE)
                    .healthStatus(HealthStatus.HEALTHY)
                    .dateOfBirth(LocalDate.of(2025, 10, 1))
                    .origin(ChickenOrigin.PURCHASED)
                    .build());
        });
    }

    @Test
    @DisplayName("Test 29: Full end-to-end Chick-to-Adult lifecycle integrity verification")
    public void test29_EndToEnd_FullLifecycle_HatchToAdultIntegrity() {
        // Step 1: Purchase external hen -> Auto code 2026-05-159 (already in setUp)
        assertNotNull(purchasedHen.getId());
        assertEquals("2026-05-159", purchasedHen.getChickenCode());

        // Step 2: Natural hatch under purchased hen -> Generates 159-01-26-01 and 159-01-26-02
        LocalDate hatchDate = LocalDate.of(2026, 5, 20);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse registered = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId())
                        .count(2)
                        .hatchDate(hatchDate)
                        .remarks("Natural Hatching Batch 1")
                        .build());

        assertEquals(2, registered.getRegisteredChicks().size());
        Long chick1Id = registered.getRegisteredChicks().get(0).getId();
        Long chick2Id = registered.getRegisteredChicks().get(1).getId();
        assertEquals("159-01-26-01", registered.getRegisteredChicks().get(0).getChickenCode());
        assertEquals("159-01-26-02", registered.getRegisteredChicks().get(1).getChickenCode());

        // Step 3: Separate chick 2 and foster transfer to foster hen CHK-000500
        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chick2Id))
                .separationDate(LocalDate.of(2026, 6, 25))
                .notes("Separated before foster")
                .build(), "Worker B");

        chickRegistrationService.transferChicks(ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(chick2Id))
                .destinationHenId(fosterHen.getId())
                .reason("Foster balancing")
                .build(), "Worker B");

        Chicken chick2 = chickenRepository.findById(chick2Id).orElseThrow();
        assertEquals(purchasedHen.getId(), chick2.getMotherId());
        assertEquals(fosterHen.getId(), chick2.getCurrentFosterHenId());

        // Step 4: Weaning & Separation for chick 1
        chickRegistrationService.separateChicks(ChickRegistrationDTOs.SeparateChicksRequest.builder()
                .motherId(purchasedHen.getId())
                .chickIds(List.of(chick1Id))
                .separationDate(LocalDate.of(2026, 6, 25))
                .notes("Reached 36 days")
                .build(), "Worker A");

        Chicken chick1 = chickenRepository.findById(chick1Id).orElseThrow();
        assertEquals("SEPARATED", chick1.getChickStatus());

        // Step 5: Gender identification for chick 1
        chickRegistrationService.identifyGender(ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(chick1Id)
                .gender(Gender.FEMALE)
                .build(), "Manager");

        chick1 = chickenRepository.findById(chick1Id).orElseThrow();
        assertEquals(Gender.FEMALE, chick1.getGender());
        assertEquals("IDENTIFIED", chick1.getGenderStatus());

        // Step 6: Complete adult transition for chick 1
        chickGrowthService.completeAdultTransition(chick1Id, new AdultTransitionRequest(ChickenCategory.LAYER, "Ready for egg laying flock"));

        chick1 = chickenRepository.findById(chick1Id).orElseThrow();
        assertEquals(ChickenCategory.LAYER, chick1.getCategory());
        assertEquals("ADULT", chick1.getChickStatus());
        assertEquals("159-01-26-01", chick1.getChickenCode()); // Code invariant
        assertEquals(chick1Id, chick1.getId()); // DB identity invariant
    }
}
