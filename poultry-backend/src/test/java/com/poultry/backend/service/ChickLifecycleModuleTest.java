package com.poultry.backend.service;

import com.poultry.backend.dto.ChickLifecycleNotificationDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ChickLifecycleModuleTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private ChickLifecycleNotificationService notificationService;

    @Autowired
    private ChickLifecycleNotificationRepository notificationRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    private Chicken motherHen1;
    private Chicken motherHen2;
    private Chicken day34Chick;
    private Chicken day35Chick1;
    private Chicken day35Chick2;
    private IncubatorBatch day25HatchingBatch;

    @BeforeEach
    void setUp() {
        motherHen1 = chickenRepository.save(Chicken.builder()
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

        motherHen2 = chickenRepository.save(Chicken.builder()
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

        day34Chick = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-00")
                .motherId(motherHen1.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("WITH_MOTHER")
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(34))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        day35Chick1 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-01")
                .motherId(motherHen1.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("WITH_MOTHER")
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(35))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        day35Chick2 = chickenRepository.save(Chicken.builder()
                .chickenCode("213-02-26-02")
                .motherId(motherHen1.getId())
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .genderStatus("PENDING")
                .chickStatus("WITH_MOTHER")
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(36))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        EggBatch eggBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-2026-001")
                .batchDate(LocalDate.now(IST_ZONE).minusDays(30))
                .sourceHen(motherHen2)
                .totalEggs(10)
                .goodEggs(10)
                .status(EggBatchStatus.INCUBATING)
                .build());

        day25HatchingBatch = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("HB-2026-001")
                .eggBatch(eggBatch)
                .sourceHen(motherHen2)
                .broodyHen(motherHen2)
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .startDate(LocalDate.now(IST_ZONE).minusDays(25))
                .expectedHatchDate(LocalDate.now(IST_ZONE).minusDays(4))
                .actualHatchDate(LocalDate.now(IST_ZONE).minusDays(4))
                .status(IncubatorStatus.COMPLETED)
                .build());
    }

    @Test
    void test1_2_Day25HatchingCompletionNotification() {
        notificationService.evaluateAllLifecycleNotifications();

        List<ChickLifecycleNotification> notifs = notificationRepository
                .findByNotificationTypeAndStatusIn(ChickLifecycleNotificationType.HATCHING_COMPLETED, List.of(ChickLifecycleNotificationStatus.ACTIVE));

        assertFalse(notifs.isEmpty());
        assertTrue(notifs.get(0).getMessage().contains("25-day natural hatching period has completed"));
        assertEquals(motherHen2.getId(), notifs.get(0).getHenId());
    }

    @Test
    void test3_4_5_Day35SeparationEligibility() {
        notificationService.evaluateAllLifecycleNotifications();

        List<ChickLifecycleNotification> sepNotifs = notificationRepository
                .findByNotificationTypeAndStatusIn(ChickLifecycleNotificationType.SEPARATION_AVAILABLE, List.of(ChickLifecycleNotificationStatus.ACTIVE));

        assertFalse(sepNotifs.isEmpty());
        // Day 34 chick is NOT counted, only day 35 and day 36 chicks are counted (2 chicks)
        assertTrue(sepNotifs.get(0).getMessage().contains("2 chicks under Hen CHK-000213 are ready"));
    }

    @Test
    void test6_7_8_SeparationNotificationResolvesWhenChicksSeparated() {
        notificationService.evaluateAllLifecycleNotifications();

        // Mark chicks as SEPARATED
        day35Chick1.setChickStatus("SEPARATED");
        day35Chick2.setChickStatus("SEPARATED");
        chickenRepository.save(day35Chick1);
        chickenRepository.save(day35Chick2);

        notificationService.evaluateAllLifecycleNotifications();

        List<ChickLifecycleNotification> activeSepNotifs = notificationRepository
                .findByNotificationTypeAndStatusIn(ChickLifecycleNotificationType.SEPARATION_AVAILABLE, List.of(ChickLifecycleNotificationStatus.ACTIVE));

        assertTrue(activeSepNotifs.isEmpty());
    }

    @Test
    void test9_10_PendingGenderNotificationWorksAndResolvesOnIdentification() {
        // Mark chicks separated
        day35Chick1.setChickStatus("SEPARATED");
        day35Chick1.setGenderStatus("PENDING");
        chickenRepository.save(day35Chick1);

        notificationService.evaluateAllLifecycleNotifications();

        List<ChickLifecycleNotification> genderNotifs = notificationRepository
                .findByNotificationTypeAndStatusIn(ChickLifecycleNotificationType.GENDER_IDENTIFICATION_PENDING, List.of(ChickLifecycleNotificationStatus.ACTIVE));

        assertFalse(genderNotifs.isEmpty());

        // Worker identifies gender
        day35Chick1.setGenderStatus("IDENTIFIED");
        day35Chick1.setGender(Gender.FEMALE);
        day35Chick2.setGenderStatus("IDENTIFIED");
        day35Chick2.setGender(Gender.MALE);
        day34Chick.setGenderStatus("IDENTIFIED");
        day34Chick.setGender(Gender.FEMALE);
        chickenRepository.save(day35Chick1);
        chickenRepository.save(day35Chick2);
        chickenRepository.save(day34Chick);

        notificationService.evaluateAllLifecycleNotifications();

        List<ChickLifecycleNotification> activeGenderNotifs = notificationRepository
                .findByNotificationTypeAndStatusIn(ChickLifecycleNotificationType.GENDER_IDENTIFICATION_PENDING, List.of(ChickLifecycleNotificationStatus.ACTIVE));

        assertTrue(activeGenderNotifs.isEmpty());
    }

    @Test
    void test13_14_15_16_DismissalAnd5MinReappearance() {
        notificationService.evaluateAllLifecycleNotifications();

        List<ChickLifecycleNotificationDTOs.ChickNotificationResponse> activeBefore = notificationService.getActiveNotificationsForCurrentFarm();
        assertFalse(activeBefore.isEmpty());

        Long notifId = activeBefore.get(0).getId();

        // Worker clicks X (dismiss)
        notificationService.dismissNotification(notifId);

        // Immediately after dismissal, should NOT be in active list
        List<ChickLifecycleNotificationDTOs.ChickNotificationResponse> activeAfterDismiss = notificationService.getActiveNotificationsForCurrentFarm();
        assertTrue(activeAfterDismiss.stream().noneMatch(n -> n.getId().equals(notifId)));

        // Simulate 5 minutes elapsed
        ChickLifecycleNotification notif = notificationRepository.findById(notifId).orElseThrow();
        notif.setDismissedAt(LocalDateTime.now(IST_ZONE).minusMinutes(6));
        notificationRepository.save(notif);

        // Re-check active list -> Should reappear!
        List<ChickLifecycleNotificationDTOs.ChickNotificationResponse> activeAfter5Mins = notificationService.getActiveNotificationsForCurrentFarm();
        assertTrue(activeAfter5Mins.stream().anyMatch(n -> n.getId().equals(notifId)));
    }

    @Test
    void test16_DuplicateEvaluationCreatesNoDuplicates() {
        notificationService.evaluateAllLifecycleNotifications();
        long count1 = notificationRepository.count();

        notificationService.evaluateAllLifecycleNotifications();
        long count2 = notificationRepository.count();

        assertEquals(count1, count2);
    }
}
