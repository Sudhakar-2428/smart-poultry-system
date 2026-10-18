package com.poultry.backend.scheduler;

import com.poultry.backend.entity.FarmNotificationSetting;
import com.poultry.backend.entity.Notification;
import com.poultry.backend.entity.NotificationType;
import com.poultry.backend.entity.RecipientRole;
import com.poultry.backend.entity.Severity;
import com.poultry.backend.entity.SourceModule;
import com.poultry.backend.repository.FarmNotificationSettingRepository;
import com.poultry.backend.repository.NotificationRepository;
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
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class EggNotificationScheduler {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final EggNotificationService eggNotificationService;
    private final EggCollectionQueueService eggCollectionQueueService;
    private final FarmNotificationSettingRepository farmNotificationSettingRepository;
    private final NotificationRepository notificationRepository;

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationStartupCatchUp() {
        log.info("Startup Catch-Up Check: Verifying Daily Egg Collection Queue & Escalations (Asia/Kolkata)...");
        LocalTime nowTime = LocalTime.now(IST_ZONE);
        LocalDate today = LocalDate.now(IST_ZONE);

        List<FarmNotificationSetting> settings = farmNotificationSettingRepository.findAll();
        if (settings.isEmpty()) {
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
            return;
        }

        for (FarmNotificationSetting setting : settings) {
            if (!Boolean.TRUE.equals(setting.getEggCollectionAlertsEnabled())) {
                continue;
            }
            Long farmId = setting.getFarmId();

            try {
                LocalTime reminderTime = LocalTime.parse(setting.getEggCollectionReminderTime());
                if (nowTime.isAfter(reminderTime)) {
                    String key = "SCHEDULER_EGG_REMINDER_1:" + farmId + ":" + today;
                    if (!notificationRepository.existsByIdempotencyKey(key)) {
                        log.info("Startup Catch-Up: Server active after {} for Farm {}. Generating queue & reminder.", reminderTime, farmId);
                        eggCollectionQueueService.generateTodayQueue();
                        eggNotificationService.triggerDaily08AMNotifications();
                        saveSchedulerRunMarker(key, farmId);
                    }
                }

                LocalTime missedEscalationTime = LocalTime.parse(setting.getMissedCollectionEscalationTime());
                if (nowTime.isAfter(missedEscalationTime)) {
                    String key = "SCHEDULER_EGG_ESCALATION_MISSED:" + farmId + ":" + today;
                    if (!notificationRepository.existsByIdempotencyKey(key)) {
                        log.info("Startup Catch-Up: Server active after {} for Farm {}. Running missed escalation.", missedEscalationTime, farmId);
                        eggNotificationService.process06PMEscalation();
                        saveSchedulerRunMarker(key, farmId);
                    }
                }

                LocalTime eodEscalationTime = LocalTime.parse(setting.getEodEscalationTime());
                if (nowTime.isAfter(eodEscalationTime)) {
                    String key = "SCHEDULER_EGG_ESCALATION_EOD:" + farmId + ":" + today;
                    if (!notificationRepository.existsByIdempotencyKey(key)) {
                        log.info("Startup Catch-Up: Server active after {} for Farm {}. Running EOD alert.", eodEscalationTime, farmId);
                        eggNotificationService.process07PMManagerEmailAlert();
                        saveSchedulerRunMarker(key, farmId);
                    }
                }
            } catch (Exception ex) {
                log.warn("Error processing startup catch-up for Farm {}: {}", farmId, ex.getMessage());
            }
        }
    }

    /**
     * Minute-level dynamic scheduler evaluating configured alert times per farm.
     */
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Kolkata")
    public void evaluateDynamicFarmAlerts() {
        LocalTime now = LocalTime.now(IST_ZONE);
        String currentTimeStr = String.format("%02d:%02d", now.getHour(), now.getMinute());
        LocalDate today = LocalDate.now(IST_ZONE);

        List<FarmNotificationSetting> settings = farmNotificationSettingRepository.findAll();
        for (FarmNotificationSetting setting : settings) {
            if (!Boolean.TRUE.equals(setting.getEggCollectionAlertsEnabled())) {
                continue;
            }

            if (Boolean.TRUE.equals(setting.getQuietHoursEnabled())) {
                if (isWithinQuietHours(currentTimeStr, setting.getQuietHoursStart(), setting.getQuietHoursEnd())) {
                    continue;
                }
            }

            Long farmId = setting.getFarmId();

            // 1st Reminder
            if (currentTimeStr.equals(setting.getEggCollectionReminderTime())) {
                String key = "SCHEDULER_EGG_REMINDER_1:" + farmId + ":" + today;
                if (!notificationRepository.existsByIdempotencyKey(key)) {
                    log.info("Dynamic Scheduler: Triggering 1st Reminder for Farm {} at {}", farmId, currentTimeStr);
                    eggCollectionQueueService.generateTodayQueue();
                    eggNotificationService.triggerDaily08AMNotifications();
                    saveSchedulerRunMarker(key, farmId);
                }
            }

            // 2nd Reminder
            if (currentTimeStr.equals(setting.getEggCollectionSecondReminderTime())) {
                String key = "SCHEDULER_EGG_REMINDER_2:" + farmId + ":" + today;
                if (!notificationRepository.existsByIdempotencyKey(key)) {
                    log.info("Dynamic Scheduler: Triggering 2nd Reminder for Farm {} at {}", farmId, currentTimeStr);
                    eggNotificationService.triggerDaily08AMNotifications();
                    saveSchedulerRunMarker(key, farmId);
                }
            }

            // Missed Collection Escalation
            if (currentTimeStr.equals(setting.getMissedCollectionEscalationTime())) {
                String key = "SCHEDULER_EGG_ESCALATION_MISSED:" + farmId + ":" + today;
                if (!notificationRepository.existsByIdempotencyKey(key)) {
                    log.info("Dynamic Scheduler: Triggering Missed Collection Escalation for Farm {} at {}", farmId, currentTimeStr);
                    eggNotificationService.process06PMEscalation();
                    saveSchedulerRunMarker(key, farmId);
                }
            }

            // EOD Escalation
            if (currentTimeStr.equals(setting.getEodEscalationTime())) {
                String key = "SCHEDULER_EGG_ESCALATION_EOD:" + farmId + ":" + today;
                if (!notificationRepository.existsByIdempotencyKey(key)) {
                    log.info("Dynamic Scheduler: Triggering EOD Escalation for Farm {} at {}", farmId, currentTimeStr);
                    eggNotificationService.process07PMManagerEmailAlert();
                    saveSchedulerRunMarker(key, farmId);
                }
            }
        }
    }

    // Preserved default cron hooks for backwards compatibility
    @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Kolkata")
    public void schedule08AMNotifications() {
        eggCollectionQueueService.generateTodayQueue();
        eggNotificationService.triggerDaily08AMNotifications();
    }

    @Scheduled(cron = "0 0 18 * * *", zone = "Asia/Kolkata")
    public void schedule06PMEscalation() {
        eggNotificationService.process06PMEscalation();
    }

    @Scheduled(cron = "0 0 19 * * *", zone = "Asia/Kolkata")
    public void schedule07PMEmailAlert() {
        eggNotificationService.process07PMManagerEmailAlert();
    }

    private boolean isWithinQuietHours(String current, String start, String end) {
        if (start == null || end == null) return false;
        if (start.compareTo(end) <= 0) {
            return current.compareTo(start) >= 0 && current.compareTo(end) <= 0;
        } else {
            return current.compareTo(start) >= 0 || current.compareTo(end) <= 0;
        }
    }

    private void saveSchedulerRunMarker(String key, Long farmId) {
        Notification marker = Notification.builder()
                .title("Scheduler Event")
                .message("Scheduler Event Executed: " + key)
                .notificationType(NotificationType.GENERAL)
                .severity(Severity.INFO)
                .sourceModule(SourceModule.EGG_COLLECTION)
                .recipientRole(RecipientRole.ADMIN)
                .farmId(farmId)
                .idempotencyKey(key)
                .isRead(true)
                .build();
        notificationRepository.save(marker);
    }
}
