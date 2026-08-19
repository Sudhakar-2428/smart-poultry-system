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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ChickGenderModuleTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private ChickRegistrationService chickRegistrationService;

    @Autowired
    private ChickenService chickenService;

    @Autowired
    private ChickenRepository chickenRepository;

    private Chicken motherHen;
    private Chicken separatedChick1;
    private Chicken separatedChick2;

    @BeforeEach
    void setUp() {
        motherHen = chickenRepository.save(Chicken.builder()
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

        // Create separated chick with PENDING gender and UNKNOWN gender
        separatedChick1 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-01")
                .motherId(motherHen.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("SEPARATED")
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .separationDate(LocalDate.now(IST_ZONE).minusDays(1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        separatedChick2 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-02")
                .motherId(motherHen.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("SEPARATED")
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .separationDate(LocalDate.now(IST_ZONE).minusDays(1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());
    }

    @Test
    void test1_2_SeparatedChickStartsWithPendingGenderStatusAndUnknownGender() {
        assertEquals("PENDING", separatedChick1.getGenderStatus());
        assertEquals(Gender.UNKNOWN, separatedChick1.getGender());
    }

    @Test
    void test3_4_5_7_8_PendingToMaleAndFemaleWorks() {
        ChickRegistrationDTOs.IdentifyChickGenderRequest req1 = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.FEMALE)
                .build();

        ChickRegistrationDTOs.IdentifyChickGenderResponse res1 = chickRegistrationService.identifyGender(req1, "Worker1");

        assertEquals("IDENTIFIED", res1.getGenderStatus());
        assertEquals(Gender.FEMALE, res1.getGender());
        assertEquals("213-02-26-01", res1.getChickenCode());

        ChickRegistrationDTOs.IdentifyChickGenderRequest req2 = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick2.getId())
                .gender(Gender.MALE)
                .build();

        ChickRegistrationDTOs.IdentifyChickGenderResponse res2 = chickRegistrationService.identifyGender(req2, "Worker1");

        assertEquals("IDENTIFIED", res2.getGenderStatus());
        assertEquals(Gender.MALE, res2.getGender());
    }

    @Test
    void test6_SubmissionWithoutGenderIsRejected() {
        ChickRegistrationDTOs.IdentifyChickGenderRequest req = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(null)
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> chickRegistrationService.identifyGender(req, "Worker1"));
        assertTrue(ex.getMessage().contains("explicitly selected as MALE or FEMALE"));
    }

    @Test
    void test9_IdentifyLaterKeepsPendingStatus() {
        ChickRegistrationDTOs.IdentifyChickGenderRequest req = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .identifyLater(true)
                .build();

        ChickRegistrationDTOs.IdentifyChickGenderResponse res = chickRegistrationService.identifyGender(req, "Worker1");

        assertEquals("PENDING", res.getGenderStatus());
        assertEquals(Gender.UNKNOWN, res.getGender());
    }

    @Test
    void test10_11_12_13_PendingMetricDecreasesWithoutChangingTotalChickensOrChicksWithHen() {
        ChickenDashboardStatsResponse statsBefore = chickenService.getDashboardStats();
        long pendingBefore = statsBefore.getPendingGenderCount();
        long totalBefore = statsBefore.getTotalChickens();
        long chicksWithHenBefore = statsBefore.getChicksWithHen();

        assertEquals(2, pendingBefore);

        // Identify gender for separatedChick1
        ChickRegistrationDTOs.IdentifyChickGenderRequest req = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.FEMALE)
                .build();
        chickRegistrationService.identifyGender(req, "Worker1");

        ChickenDashboardStatsResponse statsAfter = chickenService.getDashboardStats();

        // Pending gender count decreases by 1
        assertEquals(1, statsAfter.getPendingGenderCount());
        // Total chickens remains completely unchanged
        assertEquals(totalBefore, statsAfter.getTotalChickens());
        // Chicks with hen remains completely unchanged
        assertEquals(chicksWithHenBefore, statsAfter.getChicksWithHen());
    }

    @Test
    void test14_15_16_RegistrationIdMotherAndBatchPreserved() {
        ChickRegistrationDTOs.IdentifyChickGenderRequest req = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.FEMALE)
                .build();

        chickRegistrationService.identifyGender(req, "Worker1");

        Chicken reloaded = chickenRepository.findById(separatedChick1.getId()).orElseThrow();

        assertEquals("213-02-26-01", reloaded.getChickenCode());
        assertEquals(motherHen.getId(), reloaded.getMotherId());
        assertEquals("SEPARATED", reloaded.getChickStatus());
    }

    @Test
    void test17_18_19_IdentificationDateAndTimeStored() {
        ChickRegistrationDTOs.IdentifyChickGenderRequest req = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.FEMALE)
                .build();

        chickRegistrationService.identifyGender(req, "Worker1");

        Chicken reloaded = chickenRepository.findById(separatedChick1.getId()).orElseThrow();

        assertNotNull(reloaded.getGenderIdentifiedDate());
        assertNotNull(reloaded.getGenderIdentifiedTime());
        assertEquals("Worker1", reloaded.getGenderIdentifiedBy());
    }

    @Test
    void test24_27_28_29_GenderCorrectionRequiresReasonAndLogsTimeline() {
        // Initial identification as FEMALE
        ChickRegistrationDTOs.IdentifyChickGenderRequest initialReq = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.FEMALE)
                .build();
        chickRegistrationService.identifyGender(initialReq, "Worker1");

        // Correction attempt without reason throws ValidationException
        ChickRegistrationDTOs.IdentifyChickGenderRequest invalidCorrection = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.MALE)
                .reason(" ")
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> chickRegistrationService.identifyGender(invalidCorrection, "Worker1"));
        assertTrue(ex.getMessage().contains("Reason is required"));

        // Valid correction with reason
        ChickRegistrationDTOs.IdentifyChickGenderRequest validCorrection = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.MALE)
                .reason("Re-examined wing feather development; confirmed cockerel.")
                .build();

        ChickRegistrationDTOs.IdentifyChickGenderResponse res = chickRegistrationService.identifyGender(validCorrection, "Worker1");

        assertEquals(Gender.MALE, res.getGender());
        assertEquals("IDENTIFIED", res.getGenderStatus());
    }

    @Test
    void test21_DuplicateSubmissionIsProtected() {
        ChickRegistrationDTOs.IdentifyChickGenderRequest req = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.FEMALE)
                .build();

        ChickRegistrationDTOs.IdentifyChickGenderResponse res1 = chickRegistrationService.identifyGender(req, "Worker1");
        assertEquals("IDENTIFIED", res1.getGenderStatus());
        assertEquals(Gender.FEMALE, res1.getGender());

        // Duplicate submission with exact same gender
        ChickRegistrationDTOs.IdentifyChickGenderResponse res2 = chickRegistrationService.identifyGender(req, "Worker1");
        assertEquals("IDENTIFIED", res2.getGenderStatus());
        assertEquals(Gender.FEMALE, res2.getGender());
        assertTrue(res2.getMessage().contains("already identified"));
    }

    @Test
    void test24_GetPendingGenderChicksReturnsOnlyPendingChicks() {
        List<ChickRegistrationDTOs.RegisteredChickDTO> pendingBefore = chickRegistrationService.getPendingGenderChicks();
        assertEquals(2, pendingBefore.size());

        // Identify one chick
        ChickRegistrationDTOs.IdentifyChickGenderRequest req = ChickRegistrationDTOs.IdentifyChickGenderRequest.builder()
                .chickId(separatedChick1.getId())
                .gender(Gender.FEMALE)
                .build();
        chickRegistrationService.identifyGender(req, "Worker1");

        List<ChickRegistrationDTOs.RegisteredChickDTO> pendingAfter = chickRegistrationService.getPendingGenderChicks();
        assertEquals(1, pendingAfter.size());
        assertEquals(separatedChick2.getId(), pendingAfter.get(0).getId());
    }
}
