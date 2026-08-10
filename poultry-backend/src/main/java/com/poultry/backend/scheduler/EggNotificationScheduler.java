package com.poultry.backend.scheduler;

import com.poultry.backend.service.EggCollectionQueueService;
import com.poultry.backend.service.EggNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

@Slf4j
@Component
@RequiredArgsConstructor
public class EggNotificationScheduler {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final EggNotificationService eggNotificationService;
    private final EggCollectionQueueService eggCollectionQueueService;

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationStartupCatchUp() {
        log.info("Startup Catch-Up Check: Verifying Daily Egg Collection Queue & Escalations (Asia/Kolkata)...");
        LocalTime nowTime = LocalTime.now(IST_ZONE);
        LocalDate today = LocalDate.now(IST_ZONE);

        if (nowTime.isAfter(LocalTime.of(8, 0))) {
            log.info("Startup Catch-Up: Server active after 08:00 AM IST. Ensuring today's queue & notifications are generated for {}", today);
            eggCollectionQueueService.generateTodayQueue();
        }

        if (nowTime.isAfter(LocalTime.of(18, 0))) {
            log.info("Startup Catch-Up: Server active after 06:00 PM IST. Running 06:00 PM worker escalation check...");
            eggNotificationService.process06PMEscalation();
        }

        if (nowTime.isAfter(LocalTime.of(19, 0))) {
            log.info("Startup Catch-Up: Server active after 07:00 PM IST. Running 07:00 PM manager email alert check...");
            eggNotificationService.process07PMManagerEmailAlert();
        }
    }

    // 08:00 AM IST Daily Notification & Queue Trigger
    @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Kolkata")
    public void schedule08AMNotifications() {
        log.info("Cron Scheduler: Executing 08:00 AM IST Egg Collection Notification & Queue Job");
        eggCollectionQueueService.generateTodayQueue();
        eggNotificationService.triggerDaily08AMNotifications();
    }

    // 06:00 PM IST Escalation Job
    @Scheduled(cron = "0 0 18 * * *", zone = "Asia/Kolkata")
    public void schedule06PMEscalation() {
        log.info("Cron Scheduler: Executing 06:00 PM IST Egg Collection Worker Escalation Job");
        eggNotificationService.process06PMEscalation();
    }

    // 07:00 PM IST Manager Email Alert Job
    @Scheduled(cron = "0 0 19 * * *", zone = "Asia/Kolkata")
    public void schedule07PMEmailAlert() {
        log.info("Cron Scheduler: Executing 07:00 PM IST Manager Email Alert Escalation Job");
        eggNotificationService.process07PMManagerEmailAlert();
    }
}
