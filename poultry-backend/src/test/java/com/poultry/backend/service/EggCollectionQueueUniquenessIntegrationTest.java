package com.poultry.backend.service;

import com.poultry.backend.dto.EggCollectionQueueDTOs;
import com.poultry.backend.dto.EggRecordRequest;
import com.poultry.backend.dto.EggRecordResponse;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class EggCollectionQueueUniquenessIntegrationTest {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    private EggCollectionQueueService eggCollectionQueueService;

    @Autowired
    private EggService eggService;

    @Autowired
    private EggCollectionQueueRepository queueRepository;

    @Autowired
    private EggCollectionNotificationRepository notificationRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private ChickenTimelineRepository chickenTimelineRepository;

    @Autowired
    private ReminderHistoryRepository reminderHistoryRepository;

    @Autowired
    private NotificationAuditLogRepository notificationAuditLogRepository;

    @Autowired
    private EggCollectionRepository eggCollectionRepository;

    private Chicken hen1;
    private Chicken hen2;
    private Chicken hen3;
    private Chicken rooster;
    private Chicken chick;
    private Chicken inactiveHen;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        // 3 Active Laying Hens
        hen1 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000001")
                .name("Hen 1")
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusMonths(12))
                .build());

        hen2 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000004")
                .name("Hen 4")
                .breed(Breed.PERUVIDAI)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusMonths(10))
                .build());

        hen3 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000006")
                .name("Hen 6")
                .breed(Breed.ASEEL)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusMonths(8))
                .build());

        // Ineligible chickens
        rooster = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000002")
                .name("Rooster")
                .breed(Breed.ASEEL)
                .gender(Gender.MALE)
                .status(ChickenStatus.ACTIVE)
                .category(ChickenCategory.ROOSTER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusMonths(12))
                .build());

        chick = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000003")
                .name("Baby Chick")
                .breed(Breed.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .category(ChickenCategory.CHICK)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusDays(10))
                .build());

        inactiveHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000005")
                .name("Sold Hen")
                .breed(Breed.LEGHORN)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.SOLD)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now(IST_ZONE).minusMonths(14))
                .build());
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void cleanDatabase() {
        notificationAuditLogRepository.deleteAll();
        reminderHistoryRepository.deleteAll();
        notificationRepository.deleteAll();
        queueRepository.deleteAll();
        eggRecordRepository.deleteAll();
        eggCollectionRepository.deleteAll();
        chickenTimelineRepository.deleteAll();
        chickenRepository.deleteAll();
    }

    @Test
    @DisplayName("1. Exactly 3 active laying hens produce exactly 3 queue items (no roosters, chicks, sold hens)")
    void testThreeHensProduceThreeQueueItems() {
        LocalDate today = LocalDate.now(IST_ZONE);

        EggCollectionQueueDTOs.EggQueueSummaryResponse summary = eggCollectionQueueService.generateTodayQueue();

        assertNotNull(summary);
        assertEquals(3, summary.getTotalHens());
        assertEquals(3, summary.getItems().size());

        List<EggCollectionQueueItem> dbItems = queueRepository.findByQueueDate(today);
        assertEquals(3, dbItems.size());

        List<String> codes = dbItems.stream().map(EggCollectionQueueItem::getHenCode).toList();
        assertTrue(codes.contains("CHK-000001"));
        assertTrue(codes.contains("CHK-000004"));
        assertTrue(codes.contains("CHK-000006"));
        assertFalse(codes.contains("CHK-000002")); // rooster
        assertFalse(codes.contains("CHK-000003")); // chick
        assertFalse(codes.contains("CHK-000005")); // sold hen
    }

    @Test
    @DisplayName("2. Calling queue generation twice is idempotent and does not create duplicate items")
    void testQueueGenerationIdempotencyTwice() {
        LocalDate today = LocalDate.now(IST_ZONE);

        eggCollectionQueueService.generateTodayQueue();
        EggCollectionQueueDTOs.EggQueueSummaryResponse summary2 = eggCollectionQueueService.generateTodayQueue();

        assertEquals(3, summary2.getTotalHens());
        assertEquals(3, summary2.getItems().size());

        List<EggCollectionQueueItem> dbItems = queueRepository.findByQueueDate(today);
        assertEquals(3, dbItems.size());
    }

    @Test
    @DisplayName("3. Calling getTodayQueue and generateTodayQueue repeatedly (10 times) maintains exactly 3 queue items")
    void testRepeatedQueueCallsMaintainExactlyThreeItems() {
        LocalDate today = LocalDate.now(IST_ZONE);

        for (int i = 0; i < 10; i++) {
            eggCollectionQueueService.getTodayQueue("testUser");
            eggCollectionQueueService.generateTodayQueue();
        }

        List<EggCollectionQueueItem> dbItems = queueRepository.findByQueueDate(today);
        assertEquals(3, dbItems.size());
    }

    @Test
    @DisplayName("4. Concurrent queue generation does not insert duplicate queue items")
    void testConcurrentQueueGenerationDoesNotDuplicate() throws Exception {
        LocalDate today = LocalDate.now(IST_ZONE);

        ExecutorService executor = Executors.newFixedThreadPool(4);
        List<Callable<EggCollectionQueueDTOs.EggQueueSummaryResponse>> tasks = new ArrayList<>();

        for (int i = 0; i < 6; i++) {
            tasks.add(() -> eggCollectionQueueService.generateTodayQueue());
        }

        List<Future<EggCollectionQueueDTOs.EggQueueSummaryResponse>> results = executor.invokeAll(tasks);
        for (Future<EggCollectionQueueDTOs.EggQueueSummaryResponse> f : results) {
            assertNotNull(f.get());
        }
        executor.shutdown();

        List<EggCollectionQueueItem> dbItems = queueRepository.findByQueueDate(today);
        assertEquals(3, dbItems.size());
    }

    @Test
    @DisplayName("5. Same hen + same date cannot have duplicate items (unique constraint enforcement)")
    void testSameHenSameDateUniqueConstraint() {
        LocalDate today = LocalDate.now(IST_ZONE);

        queueRepository.save(EggCollectionQueueItem.builder()
                .queueDate(today)
                .chickenId(hen1.getId())
                .henCode(hen1.getChickenCode())
                .henName(hen1.getName())
                .status("PENDING")
                .build());

        EggCollectionQueueItem duplicate = EggCollectionQueueItem.builder()
                .queueDate(today)
                .chickenId(hen1.getId())
                .henCode(hen1.getChickenCode())
                .henName(hen1.getName())
                .status("PENDING")
                .build();

        assertThrows(DataIntegrityViolationException.class, () -> {
            queueRepository.saveAndFlush(duplicate);
        });
    }

    @Test
    @DisplayName("6. Different dates for the same hen are allowed")
    void testDifferentDatesSameHenAllowed() {
        LocalDate today = LocalDate.now(IST_ZONE);
        LocalDate yesterday = today.minusDays(1);

        EggCollectionQueueItem itemYesterday = queueRepository.saveAndFlush(EggCollectionQueueItem.builder()
                .queueDate(yesterday)
                .chickenId(hen1.getId())
                .henCode(hen1.getChickenCode())
                .henName(hen1.getName())
                .status("COMPLETED")
                .healthyEggs(1)
                .build());

        EggCollectionQueueItem itemToday = queueRepository.saveAndFlush(EggCollectionQueueItem.builder()
                .queueDate(today)
                .chickenId(hen1.getId())
                .henCode(hen1.getChickenCode())
                .henName(hen1.getName())
                .status("PENDING")
                .build());

        assertNotNull(itemYesterday.getId());
        assertNotNull(itemToday.getId());
        assertNotEquals(itemYesterday.getId(), itemToday.getId());
    }

    @Test
    @DisplayName("7. YES workflow: Recording eggs retrieves exactly one queue item and marks it COMPLETED without 2-results error")
    void testYesFlowCompletesQueueItemWithoutError() {
        LocalDate today = LocalDate.now(IST_ZONE);

        eggCollectionQueueService.generateTodayQueue();

        // Simulate user clicking YES and saving egg record via EggService
        EggRecordRequest request = EggRecordRequest.builder()
                .henId(hen1.getId())
                .recordDate(today)
                .numberOfEggs(2)
                .damagedEggs(0)
                .remarks("Collected 2 good eggs")
                .build();

        eggService.recordDailyEggs(request);

        // Verify queue item is marked COMPLETED
        Optional<EggCollectionQueueItem> queueOpt = queueRepository.findByQueueDateAndChickenId(today, hen1.getId());
        assertTrue(queueOpt.isPresent());
        EggCollectionQueueItem item = queueOpt.get();
        assertEquals("COMPLETED", item.getStatus());
        assertEquals(2, item.getHealthyEggs());
        assertEquals(0, item.getDamagedEggs());

        // Verify notification is marked COMPLETED
        Optional<EggCollectionNotification> notifOpt = notificationRepository.findFirstByChickenIdAndNotificationDate(hen1.getId(), today);
        assertTrue(notifOpt.isPresent());
        assertEquals("COMPLETED", notifOpt.get().getStatus());

        // Verify queue summary shows 1 completed, 2 unfinished (pending or escalated depending on 6pm cutoff)
        EggCollectionQueueDTOs.EggQueueSummaryResponse summary = eggCollectionQueueService.getTodayQueue("testUser");
        assertEquals(1, summary.getCompletedCount());
        assertEquals(2, summary.getPendingCount() + summary.getEscalatedCount());
        assertEquals(3, summary.getTotalHens());
    }

    @Test
    @DisplayName("8. NO workflow: Records no-egg reason and updates queue item to NO_EGG without duplicates")
    void testNoFlowUpdatesStatusWithoutDuplicates() {
        LocalDate today = LocalDate.now(IST_ZONE);

        eggCollectionQueueService.generateTodayQueue();

        EggCollectionQueueDTOs.NoEggQueueItemRequest noEggRequest = new EggCollectionQueueDTOs.NoEggQueueItemRequest();
        noEggRequest.setReason("Not Laying Today");
        noEggRequest.setRemarks("Observed in resting phase");

        EggCollectionQueueDTOs.EggQueueItemResponse res = eggCollectionQueueService.noEggQueueItemByIdentifier(hen2.getChickenCode(), noEggRequest, "Worker");

        assertNotNull(res);
        assertEquals("NO_EGG", res.getStatus());
        assertEquals("Not Laying Today", res.getNoEggReason());

        // Ensure total database items remain 3
        assertEquals(3, queueRepository.findByQueueDate(today).size());
    }

    @Test
    @DisplayName("9. STILL NOT NOW workflow: Reschedules reminder on the same queue item without creating a duplicate")
    void testStillNotNowReschedulesSameItem() {
        LocalDate today = LocalDate.now(IST_ZONE);

        eggCollectionQueueService.generateTodayQueue();

        EggCollectionQueueDTOs.RescheduleQueueItemRequest rescheduleRequest = new EggCollectionQueueDTOs.RescheduleQueueItemRequest();
        rescheduleRequest.setDurationMinutes(30);

        EggCollectionQueueDTOs.EggQueueItemResponse res = eggCollectionQueueService.rescheduleQueueItemByIdentifier(hen3.getChickenCode(), rescheduleRequest, "Worker");

        assertNotNull(res);
        assertEquals("RESCHEDULED", res.getStatus());
        assertNotNull(res.getRescheduledUntil());

        // Ensure exactly 3 items exist in database
        assertEquals(3, queueRepository.findByQueueDate(today).size());
    }
}
