package com.poultry.backend.service;

import com.poultry.backend.dto.ChickRegistrationDTOs;
import com.poultry.backend.dto.ChickenDashboardStatsResponse;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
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
class ChickTransferModuleTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private ChickRegistrationService chickRegistrationService;

    @Autowired
    private ChickenService chickenService;

    @Autowired
    private ChickenRepository chickenRepository;

    private Chicken motherHenA;
    private Chicken fosterHenB;
    private Chicken unseparatedChick;
    private Chicken separatedChick1;
    private Chicken separatedChick2;

    @BeforeEach
    void setUp() {
        motherHenA = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .name("Mother Hen A")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(200))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        fosterHenB = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000245")
                .name("Foster Hen B")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(180))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        unseparatedChick = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-00")
                .motherId(motherHenA.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("WITH_MOTHER")
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        separatedChick1 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-01")
                .motherId(motherHenA.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.FEMALE)
                .genderStatus("IDENTIFIED")
                .chickStatus("SEPARATED")
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .separationDate(LocalDate.now(IST_ZONE).minusDays(1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        separatedChick2 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-02")
                .motherId(motherHenA.getId())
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
    void test1_8_SingleSeparatedChickCanBeTransferred() {
        ChickRegistrationDTOs.TransferChickRequest req = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(separatedChick1.getId()))
                .destinationHenId(fosterHenB.getId())
                .reason("Mother hen A has insufficient chicks.")
                .build();

        ChickRegistrationDTOs.TransferChickResponse res = chickRegistrationService.transferChicks(req, "Worker1");

        assertNotNull(res);
        assertEquals(fosterHenB.getId(), res.getDestinationHenId());
        assertEquals("CHK-000245", res.getDestinationHenCode());
        assertEquals(1, res.getTransferredCount());

        Chicken reloaded = chickenRepository.findById(separatedChick1.getId()).orElseThrow();
        assertEquals(fosterHenB.getId(), reloaded.getCurrentFosterHenId());
        assertEquals("WITH_FOSTER_HEN", reloaded.getChickStatus());
        assertNotNull(reloaded.getTransferDate());
        assertEquals("Worker1", reloaded.getTransferredBy());
    }

    @Test
    void test2_WithMotherChickCannotBeTransferred() {
        ChickRegistrationDTOs.TransferChickRequest req = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(unseparatedChick.getId()))
                .destinationHenId(fosterHenB.getId())
                .reason("Attempting invalid transfer.")
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> chickRegistrationService.transferChicks(req, "Worker1"));
        assertTrue(ex.getMessage().contains("must be separated from its mother"));
    }

    @Test
    void test3_5_6_7_ValidationRulesEnforced() {
        // Missing reason
        ChickRegistrationDTOs.TransferChickRequest noReasonReq = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(separatedChick1.getId()))
                .destinationHenId(fosterHenB.getId())
                .reason("   ")
                .build();
        ValidationException ex1 = assertThrows(ValidationException.class, () -> chickRegistrationService.transferChicks(noReasonReq, "Worker1"));
        assertTrue(ex1.getMessage().contains("Reason for transfer is required"));

        // Destination is chick itself
        ChickRegistrationDTOs.TransferChickRequest selfReq = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(separatedChick1.getId()))
                .destinationHenId(separatedChick1.getId())
                .reason("Self transfer")
                .build();
        ValidationException ex2 = assertThrows(ValidationException.class, () -> chickRegistrationService.transferChicks(selfReq, "Worker1"));
        assertTrue(ex2.getMessage().contains("cannot be transferred to itself"));
    }

    @Test
    void test9_10_11_12_MultipleChickTransferIsAtomicAndPreservesCounts() {
        ChickenDashboardStatsResponse statsBefore = chickenService.getDashboardStats();
        long totalBefore = statsBefore.getTotalChickens();

        ChickRegistrationDTOs.TransferChickRequest req = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(separatedChick1.getId(), separatedChick2.getId()))
                .destinationHenId(fosterHenB.getId())
                .reason("Batch transfer to foster hen B.")
                .build();

        ChickRegistrationDTOs.TransferChickResponse res = chickRegistrationService.transferChicks(req, "Worker1");

        assertEquals(2, res.getTransferredCount());

        ChickenDashboardStatsResponse statsAfter = chickenService.getDashboardStats();
        // Total chickens remains completely unchanged
        assertEquals(totalBefore, statsAfter.getTotalChickens());
    }

    @Test
    void test13_14_15_16_17_18_BiologicalAttributesPreserved() {
        ChickRegistrationDTOs.TransferChickRequest req = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(separatedChick1.getId()))
                .destinationHenId(fosterHenB.getId())
                .reason("Preservation test.")
                .build();

        chickRegistrationService.transferChicks(req, "Worker1");

        Chicken reloaded = chickenRepository.findById(separatedChick1.getId()).orElseThrow();

        // Registration ID unchanged
        assertEquals("213-02-26-01", reloaded.getChickenCode());
        // Biological Mother unchanged
        assertEquals(motherHenA.getId(), reloaded.getMotherId());
        // Gender unchanged
        assertEquals(Gender.FEMALE, reloaded.getGender());
        // Gender status unchanged
        assertEquals("IDENTIFIED", reloaded.getGenderStatus());
        // Foster Hen updated
        assertEquals(fosterHenB.getId(), reloaded.getCurrentFosterHenId());
    }

    @Test
    void test22_23_DuplicateTransferAndReTransfer() {
        ChickRegistrationDTOs.TransferChickRequest req1 = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(separatedChick1.getId()))
                .destinationHenId(fosterHenB.getId())
                .reason("First transfer.")
                .build();

        chickRegistrationService.transferChicks(req1, "Worker1");

        // Repeat transfer to same foster hen is rejected
        ValidationException ex = assertThrows(ValidationException.class, () -> chickRegistrationService.transferChicks(req1, "Worker1"));
        assertTrue(ex.getMessage().contains("already currently assigned to foster hen"));

        // Re-transfer back to another hen works
        ChickRegistrationDTOs.TransferChickRequest req2 = ChickRegistrationDTOs.TransferChickRequest.builder()
                .chickIds(List.of(separatedChick1.getId()))
                .destinationHenId(motherHenA.getId())
                .reason("Re-transfer to original mother hen.")
                .build();

        ChickRegistrationDTOs.TransferChickResponse res2 = chickRegistrationService.transferChicks(req2, "Worker1");
        assertEquals(motherHenA.getId(), res2.getDestinationHenId());
    }
}
