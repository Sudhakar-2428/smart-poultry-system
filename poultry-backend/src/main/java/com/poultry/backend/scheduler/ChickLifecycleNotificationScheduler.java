package com.poultry.backend.scheduler;

import com.poultry.backend.service.ChickLifecycleNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.ZoneId;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChickLifecycleNotificationScheduler {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final ChickLifecycleNotificationService notificationService;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartupCheck() {
        log.info("Startup Check: Evaluating Chick Lifecycle Notifications (Asia/Kolkata)...");
        try {
            notificationService.evaluateAllLifecycleNotifications();
        } catch (Exception e) {
            log.error("Failed to evaluate chick lifecycle notifications on startup", e);
        }
    }

    // Runs every minute to evaluate lifecycle states and 5-minute dismissal window
    @Scheduled(fixedRate = 60000)
    public void scheduleLifecycleEvaluation() {
        log.debug("Cron Scheduler: Running periodic Chick Lifecycle Notification check");
        try {
            notificationService.evaluateAllLifecycleNotifications();
        } catch (Exception e) {
            log.error("Failed periodic chick lifecycle notification check", e);
        }
    }
}
