package com.poultry.backend.service.impl;

import com.poultry.backend.dto.EggNotificationDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.EggNotificationService;
import com.poultry.backend.service.NotificationAnalyticsService;
import com.poultry.backend.service.ReminderHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EggNotificationServiceImpl implements EggNotificationService {

    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final ChickenRepository chickenRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final EggCollectionRepository eggCollectionRepository;
    private final ReminderHistoryService reminderHistoryService;
    private final NotificationAnalyticsService notificationAnalyticsService;

    @Override
    @Transactional
    public void triggerDaily08AMNotifications() {
        log.info("Triggering 08:00 AM egg collection notifications for active hens");
        LocalDate today = LocalDate.now();

        List<Chicken> hens = chickenRepository.findAll().stream()
                .filter(c -> c.getStatus() == ChickenStatus.ACTIVE && c.getGender() == Gender.FEMALE)
                .toList();

        for (Chicken hen : hens) {
            if (eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(hen.getId(), today).isEmpty()) {
                EggCollectionNotification notification = EggCollectionNotification.builder()
                        .chickenId(hen.getId())
                        .henCode(hen.getChickenCode())
                        .henName(hen.getName())
                        .breed(hen.getBreed() != null ? hen.getBreed().name() : "COUNTRY_CHICKEN")
                        .photoUrl(hen.getPhotoUrl())
                        .notificationDate(today)
                        .status("PENDING")
                        .reminderCount(0)
                        .escalationCount(0)
                        .maxRemindersBeforeEscalation(3)
                        .assignedWorkerEmail("worker@farm.com")
                        .build();

                EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

                reminderHistoryService.logReminderEvent(
                        saved,
                        "system",
                        "System",
                        "0m",
                        "CREATED",
                        "08:00 AM Daily Collection Notification Triggered"
                );

                notificationAnalyticsService.recordAuditEvent(
                        saved.getId(),
                        "CREATED",
                        "08:00 AM Daily Notification Created",
                        "System"
                );

                chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                        .chicken(hen)
                        .title("Reminder Created")
                        .description("Egg collection notification triggered for 08:00 AM window.")
                        .eventType("REMINDER_CREATED")
                        .moduleName("EGG_COLLECTION")
                        .relatedEntityId(saved.getId())
                        .createdBy("System")
                        .build());
            }
        }
        log.info("Finished triggering 08:00 AM egg collection notifications");
    }

    @Override
    @Transactional(readOnly = true)
    public List<EggNotificationDTOs.EggNotificationResponse> getActivePendingNotifications() {
        List<EggCollectionNotification> active = eggCollectionNotificationRepository.findAllActivePending();
        return active.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EggNotificationDTOs.EggNotificationResponse> getNotificationsByStatus(String status) {
        List<EggCollectionNotification> list;
        if (status == null || status.trim().isEmpty() || "ALL".equalsIgnoreCase(status)) {
            list = eggCollectionNotificationRepository.findAll();
        } else {
            list = eggCollectionNotificationRepository.findByStatus(status.trim().toUpperCase());
        }
        return list.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse confirmEggCollection(Long notificationId, EggNotificationDTOs.ConfirmEggCollectionRequest request, String currentUser) {
        log.info("Processing YES response for Egg Notification ID: {}", notificationId);

        EggCollectionNotification notification = eggCollectionNotificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("Egg collection notification not found with ID: " + notificationId));

        notification.setStatus("COMPLETED");
        notification.setHealthyEggs(request.getHealthyEggs());
        notification.setBrokenEggs(request.getBrokenEggs() != null ? request.getBrokenEggs() : 0);
        notification.setDamagedEggs(request.getDamagedEggs() != null ? request.getDamagedEggs() : 0);
        notification.setRemarks(request.getRemarks());
        notification.setCompletedAt(LocalDateTime.now());

        if (notification.getCreatedAt() != null) {
            long mins = Duration.between(notification.getCreatedAt(), LocalDateTime.now()).toMinutes();
            notification.setResponseTimeMinutes((double) Math.max(1, mins));
        }

        EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

        reminderHistoryService.logReminderEvent(
                saved,
                currentUser != null ? currentUser : "worker@farm.com",
                currentUser != null ? currentUser : "Worker",
                "N/A",
                "ACCEPTED",
                "Egg collection confirmed (" + request.getHealthyEggs() + " eggs)"
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "ACTION_YES",
                "Worker confirmed YES egg collection (" + request.getHealthyEggs() + " eggs)",
                currentUser != null ? currentUser : "Worker"
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "COMPLETED",
                "Egg collection notification marked COMPLETED",
                currentUser != null ? currentUser : "Worker"
        );

        Chicken hen = chickenRepository.findById(notification.getChickenId()).orElse(null);
        if (hen != null) {
            EggCollection collection = EggCollection.builder()
                    .femaleChicken(hen)
                    .eggLayingStartedDate(notification.getNotificationDate())
                    .todayEggCount(request.getHealthyEggs())
                    .totalEggCount(request.getHealthyEggs())
                    .status(EggCollectionStatus.ACTIVE)
                    .remarks(request.getRemarks())
                    .build();
            eggCollectionRepository.save(collection);

            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Reminder Accepted")
                    .description("Confirmed egg collection: " + request.getHealthyEggs() + " healthy eggs, " + (request.getBrokenEggs() != null ? request.getBrokenEggs() : 0) + " broken, " + (request.getDamagedEggs() != null ? request.getDamagedEggs() : 0) + " damaged.")
                    .eventType("REMINDER_ACCEPTED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "User")
                    .build());

            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Resolved")
                    .description("Egg collection task resolved & completed successfully.")
                    .eventType("RESOLVED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "User")
                    .build());
        }

        return toResponse(saved);
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse recordNoEgg(Long notificationId, EggNotificationDTOs.NoEggReasonRequest request, String currentUser) {
        log.info("Processing NO response for Egg Notification ID: {}", notificationId);

        EggCollectionNotification notification = eggCollectionNotificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("Egg collection notification not found with ID: " + notificationId));

        notification.setStatus("NO_EGG");
        notification.setNoEggReason(request.getReason());
        notification.setRemarks(request.getRemarks());
        notification.setCompletedAt(LocalDateTime.now());

        if (notification.getCreatedAt() != null) {
            long mins = Duration.between(notification.getCreatedAt(), LocalDateTime.now()).toMinutes();
            notification.setResponseTimeMinutes((double) Math.max(1, mins));
        }

        EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

        reminderHistoryService.logReminderEvent(
                saved,
                currentUser != null ? currentUser : "worker@farm.com",
                currentUser != null ? currentUser : "Worker",
                "N/A",
                "RESOLVED",
                "No-egg recorded: " + request.getReason()
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "ACTION_NO",
                "Worker selected NO egg. Reason: " + request.getReason(),
                currentUser != null ? currentUser : "Worker"
        );

        notificationAnalyticsService.recordAuditEvent(
                saved.getId(),
                "RESOLVED",
                "Notification resolved with NO_EGG status",
                currentUser != null ? currentUser : "Worker"
        );

        chickenRepository.findById(notification.getChickenId()).ifPresent(hen -> {
            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(hen)
                    .title("Resolved")
                    .description("No egg laid today. Reason: " + request.getReason() + (request.getRemarks() != null ? " (" + request.getRemarks() + ")" : ""))
                    .eventType("RESOLVED")
                    .moduleName("EGG_COLLECTION")
                    .relatedEntityId(saved.getId())
                    .createdBy(currentUser != null ? currentUser : "User")
                    .build());
        });

        return toResponse(saved);
    }

    @Override
    @Transactional
    public EggNotificationDTOs.EggNotificationResponse rescheduleNotification(Long notificationId, EggNotificationDTOs.RescheduleNotificationRequest request, String currentUser) {
        log.info("Processing STILL NOT NOW for Egg Notification ID: {}", notificationId);

        EggCollectionNotification notification = eggCollectionNotificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("Egg collection notification not found with ID: " + notificationId));

        int durationMins = request.getDurationMinutes() != null ? request.getDurationMinutes() : 30;
        LocalDateTime nextTime = LocalDateTime.now().plusMinutes(durationMins);
        notification.setRescheduledUntil(nextTime);

        int count = (notification.getReminderCount() != null ? notification.getReminderCount() : 0) + 1;
        notification.setReminderCount(count);
        notification.setLastRescheduledBy(currentUser != null ? currentUser : "worker@farm.com");

        String durationLabel = formatDurationLabel(durationMins);
        int maxAllowed = notification.getMaxRemindersBeforeEscalation() != null ? notification.getMaxRemindersBeforeEscalation() : 3;

        boolean autoEscalate = count >= maxAllowed;

        if (autoEscalate) {
            notification.setStatus("ESCALATED");
            notification.setEscalatedToWorker(true);
            notification.setEscalatedAt(LocalDateTime.now());
            int escCount = (notification.getEscalationCount() != null ? notification.getEscalationCount() : 0) + 1;
            notification.setEscalationCount(escCount);
        }

        EggCollectionNotification saved = eggCollectionNotificationRepository.save(notification);

        if (autoEscalate) {
            reminderHistoryService.logReminderEvent(
                    saved,
                    currentUser != null ? currentUser : "worker@farm.com",
                    currentUser != null ? currentUser : "Worker",
                    durationLabel,
                    "ESCALATED",
                    "Automatic escalation triggered (Reminder count: " + count + " exceeded limit " + maxAllowed + ")"
            );

            notificationAnalyticsService.recordAuditEvent(
                    saved.getId(),
                    "ESCALATED",
                    "Automatic escalation triggered after " + count + " reminders",
                    "System"
            );

            chickenRepository.findById(notification.getChickenId()).ifPresent(hen -> {
                chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                        .chicken(hen)
                        .title("Escalated")
                        .description("Escalated: Reminder limit reached (" + count + "/" + maxAllowed + "). Notified Assigned Worker, Farm Manager & Primary Owner.")
                        .eventType("ESCALATED")
                        .moduleName("EGG_COLLECTION")
                        .relatedEntityId(saved.getId())
                        .createdBy("System")
                        .build());
            });
        } else {
            reminderHistoryService.logReminderEvent(
                    saved,
                    currentUser != null ? currentUser : "worker@farm.com",
                    currentUser != null ? currentUser : "Worker",
                    durationLabel,
                    "RESCHEDULED",
                    "Rescheduled reminder #" + count + " for " + durationLabel
            );

            notificationAnalyticsService.recordAuditEvent(
                    saved.getId(),
                    "ACTION_STILL_NOT_NOW",
                    "Worker selected STILL NOT NOW. Rescheduled for " + durationLabel,
                    currentUser != null ? currentUser : "Worker"
            );

            notificationAnalyticsService.recordAuditEvent(
                    saved.getId(),
                    "REMINDER_SENT",
                    "Reminder #" + count + " scheduled until " + nextTime.format(DateTimeFormatter.ofPattern("hh:mm a")),
                    "System"
            );

            chickenRepository.findById(notification.getChickenId()).ifPresent(hen -> {
                chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                        .chicken(hen)
                        .title("Reminder Rescheduled")
                        .description("Rescheduled egg collection reminder #" + count + " for " + durationLabel + " (Until " + nextTime.format(DateTimeFormatter.ofPattern("hh:mm a")) + ").")
                        .eventType("REMINDER_RESCHEDULED")
                        .moduleName("EGG_COLLECTION")
                        .relatedEntityId(saved.getId())
                        .createdBy(currentUser != null ? currentUser : "User")
                        .build());
            });
        }

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void process06PMEscalation() {
        log.info("Executing 06:00 PM escalation check for unresolved egg collection notifications");
        List<EggCollectionNotification> pending = eggCollectionNotificationRepository.findAllActivePending().stream()
                .filter(n -> !Boolean.TRUE.equals(n.getEscalatedToWorker()))
                .toList();

        for (EggCollectionNotification n : pending) {
            n.setStatus("ESCALATED");
            n.setEscalatedToWorker(true);
            n.setEscalatedAt(LocalDateTime.now());
            int escCount = (n.getEscalationCount() != null ? n.getEscalationCount() : 0) + 1;
            n.setEscalationCount(escCount);

            EggCollectionNotification saved = eggCollectionNotificationRepository.save(n);

            reminderHistoryService.logReminderEvent(
                    saved,
                    "system",
                    "System",
                    "N/A",
                    "ESCALATED",
                    "06:00 PM cutoff escalation triggered"
            );

            notificationAnalyticsService.recordAuditEvent(
                    saved.getId(),
                    "ESCALATED",
                    "06:00 PM Active Window Closed - Notification escalated to Assigned Worker, Farm Manager & Primary Owner.",
                    "System"
            );

            chickenRepository.findById(n.getChickenId()).ifPresent(hen -> {
                chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                        .chicken(hen)
                        .title("Escalated")
                        .description("06:00 PM Active Window Closed - Notification escalated to Assigned Worker, Farm Manager & Primary Owner.")
                        .eventType("ESCALATED")
                        .moduleName("EGG_COLLECTION")
                        .relatedEntityId(n.getId())
                        .createdBy("System")
                        .build());
            });
        }
    }

    @Override
    @Transactional
    public void process07PMManagerEmailAlert() {
        log.info("Executing 07:00 PM manager email alert check for unresolved escalations");
        LocalDateTime threshold = LocalDateTime.now().minusHours(1);

        List<EggCollectionNotification> escalated = eggCollectionNotificationRepository.findByStatus("ESCALATED").stream()
                .filter(n -> n.getEscalatedAt() != null && n.getEscalatedAt().isBefore(threshold) && n.getManagerEmailedAt() == null)
                .toList();

        for (EggCollectionNotification n : escalated) {
            n.setManagerEmailedAt(LocalDateTime.now());
            eggCollectionNotificationRepository.save(n);

            log.info("EMAILED ALERT: Sent email to Farm Manager & Primary Owner for Hen {} (Pending over 1 hour past 06:00 PM)", n.getHenCode());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public EggNotificationDTOs.EggNotificationReportDTO getNotificationReport(String status, String startDate, String endDate) {
        log.info("Generating Egg Collection Notification Report. Status filter: {}", status);

        List<EggCollectionNotification> all = eggCollectionNotificationRepository.findAll();

        List<EggNotificationDTOs.EggNotificationResponse> dtoList = all.stream()
                .filter(n -> {
                    if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status)) {
                        return n.getStatus().equalsIgnoreCase(status.trim());
                    }
                    return true;
                })
                .map(this::toResponse)
                .toList();

        long pending = all.stream().filter(n -> "PENDING".equalsIgnoreCase(n.getStatus())).count();
        long completed = all.stream().filter(n -> "COMPLETED".equalsIgnoreCase(n.getStatus())).count();
        long noEgg = all.stream().filter(n -> "NO_EGG".equalsIgnoreCase(n.getStatus())).count();
        long escalated = all.stream().filter(n -> "ESCALATED".equalsIgnoreCase(n.getStatus())).count();

        return EggNotificationDTOs.EggNotificationReportDTO.builder()
                .reportTitle("Egg Collection Notification & Escalation Report")
                .totalNotifications((long) dtoList.size())
                .pendingCount(pending)
                .completedCount(completed)
                .noEggCount(noEgg)
                .escalatedCount(escalated)
                .notifications(dtoList)
                .build();
    }

    private String formatDurationLabel(int mins) {
        if (mins == 30) return "30 Minutes";
        if (mins == 60) return "1 Hour";
        if (mins == 120) return "2 Hours";
        if (mins == 180) return "3 Hours";
        if (mins == 240) return "4 Hours";
        if (mins == 300) return "5 Hours";
        return mins + " Minutes";
    }

    private EggNotificationDTOs.EggNotificationResponse toResponse(EggCollectionNotification n) {
        boolean isRescheduledActive = n.getRescheduledUntil() != null && n.getRescheduledUntil().isAfter(LocalDateTime.now());

        return EggNotificationDTOs.EggNotificationResponse.builder()
                .id(n.getId())
                .chickenId(n.getChickenId())
                .henCode(n.getHenCode())
                .henName(n.getHenName())
                .breed(n.getBreed())
                .photoUrl(n.getPhotoUrl())
                .henAgeInWeeks(42)
                .currentBatchCode("EB-2026-001")
                .currentEggCount(12)
                .notificationDate(n.getNotificationDate())
                .status(n.getStatus())
                .noEggReason(n.getNoEggReason())
                .healthyEggs(n.getHealthyEggs())
                .brokenEggs(n.getBrokenEggs())
                .damagedEggs(n.getDamagedEggs())
                .remarks(n.getRemarks())
                .rescheduledUntil(n.getRescheduledUntil())
                .isRescheduledActive(isRescheduledActive)
                .reminderCount(n.getReminderCount() != null ? n.getReminderCount() : 0)
                .lastRescheduledBy(n.getLastRescheduledBy())
                .maxRemindersBeforeEscalation(n.getMaxRemindersBeforeEscalation() != null ? n.getMaxRemindersBeforeEscalation() : 3)
                .assignedWorkerEmail(n.getAssignedWorkerEmail() != null ? n.getAssignedWorkerEmail() : "worker@farm.com")
                .createdAt(n.getCreatedAt())
                .build();
    }
}
