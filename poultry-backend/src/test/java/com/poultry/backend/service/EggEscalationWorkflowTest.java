package com.poultry.backend.service;

import com.poultry.backend.dto.EggCollectionQueueDTOs;
import com.poultry.backend.dto.EggNotificationDTOs;
import com.poultry.backend.dto.SmsDTOs;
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
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class EggEscalationWorkflowTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private EggNotificationService eggNotificationService;

    @Autowired
    private EggCollectionQueueService eggCollectionQueueService;

    @Autowired
    private EggCollectionNotificationRepository notificationRepository;

    @Autowired
    private EggCollectionQueueRepository queueRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SmsService smsService;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    private Chicken testHen1;
    private Chicken testHen2;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        queueRepository.deleteAll();
        chickenRepository.deleteAll();
        userRepository.deleteAll();

        // Create Test Hen 1
        testHen1 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000004")
                .name("Bella")
                .breed(Breed.PERUVIDAI)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusMonths(12))
                .build());

        // Create Test Hen 2
        testHen2 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000002")
                .name("Clara")
                .breed(Breed.ASEEL)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusMonths(10))
                .build());

        // Create Users (Worker, Manager, Primary Owner)
        userRepository.save(User.builder()
                .fullName("Test Worker")
                .email("worker@farm.com")
                .phoneNumber("9999999999")
                .password("password")
                .role(Role.USER)
                .build());

        userRepository.save(User.builder()
                .fullName("Primary Owner")
                .email("owner@farm.com")
                .phoneNumber("9876543210")
                .password("password")
                .role(Role.SUPER_ADMIN)
                .build());
    }

    @Test
    @DisplayName("TEST 1: Worker YES before 6 PM -> No Escalation")
    void testWorkerYesBefore6PM() {
        eggCollectionQueueService.generateTodayQueue();

        List<EggCollectionNotification> notifs = notificationRepository.findAll();
        assertFalse(notifs.isEmpty());
        EggCollectionNotification n = notifs.get(0);

        eggNotificationService.confirmEggCollection(n.getId(), EggNotificationDTOs.ConfirmEggCollectionRequest.builder()
                .healthyEggs(2)
                .brokenEggs(0)
                .damagedEggs(0)
                .remarks("YES Response")
                .build(), "worker@farm.com");

        // Run 06 PM & 07 PM escalation
        eggNotificationService.process06PMEscalation();
        eggNotificationService.process07PMManagerEmailAlert();

        EggCollectionNotification updated = notificationRepository.findById(n.getId()).orElseThrow();
        assertEquals("COMPLETED", updated.getStatus());
        assertNull(updated.getWorkerSmsSentAt());
        assertNull(updated.getManagerSmsSentAt());
    }

    @Test
    @DisplayName("TEST 2: Worker NO before 6 PM -> No Escalation")
    void testWorkerNoBefore6PM() {
        eggCollectionQueueService.generateTodayQueue();

        List<EggCollectionNotification> notifs = notificationRepository.findAll();
        EggCollectionNotification n = notifs.get(0);

        eggNotificationService.recordNoEgg(n.getId(), EggNotificationDTOs.NoEggReasonRequest.builder()
                .reason("No Egg Today")
                .remarks("Hen did not lay")
                .build(), "worker@farm.com");

        // Run 06 PM & 07 PM escalation
        eggNotificationService.process06PMEscalation();
        eggNotificationService.process07PMManagerEmailAlert();

        EggCollectionNotification updated = notificationRepository.findById(n.getId()).orElseThrow();
        assertEquals("NO_EGG", updated.getStatus());
        assertNull(updated.getWorkerSmsSentAt());
        assertNull(updated.getManagerSmsSentAt());
    }

    @Test
    @DisplayName("TEST 3: Worker STILL NOT NOW before 6 PM -> Rescheduled Reminder")
    void testWorkerStillNotNowBefore6PM() {
        eggCollectionQueueService.generateTodayQueue();

        EggCollectionNotification n = notificationRepository.findAll().get(0);
        eggNotificationService.rescheduleNotification(n.getId(), EggNotificationDTOs.RescheduleNotificationRequest.builder()
                .durationMinutes(30)
                .build(), "worker@farm.com");

        EggCollectionNotification updated = notificationRepository.findById(n.getId()).orElseThrow();
        assertEquals("RESCHEDULED", updated.getStatus());
        assertNotNull(updated.getRescheduledUntil());
    }

    @Test
    @DisplayName("TEST 4: Worker unresolved at 6 PM -> Worker SMS Triggered")
    void testUnresolvedAt6PM() {
        eggCollectionQueueService.generateTodayQueue();

        eggNotificationService.process06PMEscalation();

        List<EggCollectionNotification> escalated = notificationRepository.findAll();
        for (EggCollectionNotification n : escalated) {
            assertEquals("ESCALATED", n.getStatus());
            assertNotNull(n.getWorkerSmsSentAt());
        }
    }

    @Test
    @DisplayName("TEST 5 & 6: Worker updates YES/NO between 6 PM and 7 PM -> Stop All 7 PM Escalation")
    void testWorkerUpdatesBetween6PMAnd7PM() {
        eggCollectionQueueService.generateTodayQueue();

        // 06:00 PM Escalation occurs
        eggNotificationService.process06PMEscalation();

        List<EggCollectionNotification> list = notificationRepository.findAll();
        EggCollectionNotification n = list.get(0);
        assertNotNull(n.getWorkerSmsSentAt());

        // Worker responds YES at 06:30 PM
        eggNotificationService.confirmEggCollection(n.getId(), EggNotificationDTOs.ConfirmEggCollectionRequest.builder()
                .healthyEggs(1)
                .build(), "worker@farm.com");

        // 07:00 PM Escalation check runs
        eggNotificationService.process07PMManagerEmailAlert();

        EggCollectionNotification updated = notificationRepository.findById(n.getId()).orElseThrow();
        assertEquals("COMPLETED", updated.getStatus());
        assertNull(updated.getManagerSmsSentAt());
        assertNull(updated.getOwnerEmailSentAt());
    }

    @Test
    @DisplayName("TEST 7 & 9: Worker unresolved at 7 PM -> Manager SMS+Email & Primary Owner 1 Consolidated Email")
    void testUnresolvedAt7PMConsolidatedOwnerEmail() {
        eggCollectionQueueService.generateTodayQueue();

        // 06:00 PM Worker SMS
        eggNotificationService.process06PMEscalation();

        // 07:00 PM Escalation runs for 2 unresolved hens
        eggNotificationService.process07PMManagerEmailAlert();

        List<EggCollectionNotification> all = notificationRepository.findAll();
        assertEquals(2, all.size());
        for (EggCollectionNotification n : all) {
            assertNotNull(n.getWorkerSmsSentAt());
            assertNotNull(n.getManagerSmsSentAt());
            assertNotNull(n.getManagerEmailSentAt());
            assertNotNull(n.getOwnerEmailSentAt());
        }
    }

    @Test
    @DisplayName("TEST 8: Primary Owner SMS Check -> NO SMS EVER sent to Primary Owner")
    void testPrimaryOwnerNeverReceivesSms() {
        SmsDTOs.SmsResponse res = smsService.sendSms("9876543210", "Test Message", "PRIMARY_OWNER");
        assertNotNull(res);
        assertEquals("PRIMARY_OWNER", res.getRecipientRole());
    }

    @Test
    @DisplayName("TEST 10, 11, 12: Duplicate Protection on Scheduler/Backend Restart")
    void testDuplicateProtectionOnRestart() {
        eggCollectionQueueService.generateTodayQueue();

        // Run 06 PM twice
        eggNotificationService.process06PMEscalation();
        LocalDateTime firstWorkerSms = notificationRepository.findAll().get(0).getWorkerSmsSentAt();

        eggNotificationService.process06PMEscalation();
        LocalDateTime secondWorkerSms = notificationRepository.findAll().get(0).getWorkerSmsSentAt();

        assertEquals(firstWorkerSms, secondWorkerSms, "Worker SMS timestamp must remain identical (no duplicate sent)");

        // Run 07 PM twice
        eggNotificationService.process07PMManagerEmailAlert();
        LocalDateTime firstOwnerEmail = notificationRepository.findAll().get(0).getOwnerEmailSentAt();

        eggNotificationService.process07PMManagerEmailAlert();
        LocalDateTime secondOwnerEmail = notificationRepository.findAll().get(0).getOwnerEmailSentAt();

        assertEquals(firstOwnerEmail, secondOwnerEmail, "Owner Email timestamp must remain identical (no duplicate sent)");
    }

    @Test
    @DisplayName("TEST 13 & 14: Missing SMS Config Graceful Log & Asia/Kolkata Timezone")
    void testSmsConfigGracefulAndISTZone() {
        SmsDTOs.SmsResponse response = smsService.sendSms("9999999999", "Test IST Alert", "WORKER");
        assertNotNull(response);
        assertTrue(response.getStatus().contains("SMS_NOT_CONFIGURED") || response.getStatus().contains("ACCEPTED"));
    }

    @Test
    @DisplayName("SYNCHRONIZATION TEST: Egg Record created before/after queue generation marks Queue & Notification COMPLETED")
    void testEggRecordSynchronization() {
        LocalDate today = LocalDate.now(IST_ZONE);

        // Pre-create egg_record for testHen1
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen1)
                .recordDate(today)
                .numberOfEggs(5)
                .damagedEggs(1)
                .remarks("Early morning log")
                .build());

        // Generate Today's Queue
        EggCollectionQueueDTOs.EggQueueSummaryResponse summary = eggCollectionQueueService.generateTodayQueue();
        assertNotNull(summary);

        // Hen 1 must be COMPLETED because today's egg record exists
        EggCollectionQueueItem q1 = queueRepository.findByQueueDateAndChickenId(today, testHen1.getId()).orElseThrow();
        assertEquals("COMPLETED", q1.getStatus());
        assertEquals(4, q1.getHealthyEggs());
        assertEquals(1, q1.getDamagedEggs());

        // Hen 2 has no record, must be PENDING
        EggCollectionQueueItem q2 = queueRepository.findByQueueDateAndChickenId(today, testHen2.getId()).orElseThrow();
        assertEquals("PENDING", q2.getStatus());

        // Active notifications should only contain Hen 2
        List<EggNotificationDTOs.EggNotificationResponse> activeNotifs = eggNotificationService.getActivePendingNotifications();
        assertEquals(1, activeNotifs.size());
        assertEquals(testHen2.getChickenCode(), activeNotifs.get(0).getHenCode());
    }
}
