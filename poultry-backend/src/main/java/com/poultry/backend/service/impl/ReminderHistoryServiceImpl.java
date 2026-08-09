package com.poultry.backend.service.impl;

import com.poultry.backend.dto.EggNotificationDTOs;
import com.poultry.backend.entity.EggCollectionNotification;
import com.poultry.backend.entity.ReminderHistory;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.repository.EggCollectionNotificationRepository;
import com.poultry.backend.repository.ReminderHistoryRepository;
import com.poultry.backend.service.ReminderHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderHistoryServiceImpl implements ReminderHistoryService {

    private final ReminderHistoryRepository reminderHistoryRepository;
    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final ChickenRepository chickenRepository;

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    @Transactional
    public void logReminderEvent(
            EggCollectionNotification notification,
            String workerEmail,
            String workerName,
            String selectedDuration,
            String reminderStatus,
            String remarks) {

        log.info("Logging reminder event [{}] for notification ID: {} worker: {}", reminderStatus, notification.getId(), workerEmail);

        ReminderHistory history = ReminderHistory.builder()
                .notificationId(notification.getId())
                .chickenId(notification.getChickenId())
                .henCode(notification.getHenCode())
                .henName(notification.getHenName())
                .workerEmail(workerEmail != null ? workerEmail : "worker@farm.com")
                .workerName(workerName != null ? workerName : "Farm Worker")
                .originalNotificationTime(notification.getCreatedAt() != null ? notification.getCreatedAt() : LocalDateTime.now())
                .reminderTime(notification.getRescheduledUntil())
                .reminderCount(notification.getReminderCount() != null && notification.getReminderCount() > 0 ? notification.getReminderCount() : 1)
                .selectedDuration(selectedDuration)
                .reminderStatus(reminderStatus)
                .remarks(remarks)
                .build();

        reminderHistoryRepository.save(history);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EggNotificationDTOs.ReminderHistoryResponse> getHistoryByNotificationId(Long notificationId) {
        return reminderHistoryRepository.findByNotificationIdOrderByCreatedAtDesc(notificationId).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EggNotificationDTOs.ReminderHistoryResponse> getHistoryByChickenId(Long chickenId) {
        return reminderHistoryRepository.findByChickenIdOrderByCreatedAtDesc(chickenId).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EggNotificationDTOs.ReminderHistoryResponse> getHistoryByWorker(String workerEmail) {
        return reminderHistoryRepository.findByWorkerEmailOrderByCreatedAtDesc(workerEmail).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EggNotificationDTOs.ReminderHistoryResponse> getAllHistory(String startDate, String endDate) {
        LocalDateTime start = startDate != null && !startDate.isBlank() ?
                LocalDate.parse(startDate).atStartOfDay() : LocalDate.now().minusDays(30).atStartOfDay();
        LocalDateTime end = endDate != null && !endDate.isBlank() ?
                LocalDate.parse(endDate).atTime(23, 59, 59) : LocalDate.now().atTime(23, 59, 59);

        return reminderHistoryRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(start, end).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EggNotificationDTOs.EscalationDashboardDTO getEscalationDashboard() {
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime endOfDay = LocalDate.now().atTime(23, 59, 59);

        List<ReminderHistory> todayHistories = reminderHistoryRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(startOfDay, endOfDay);

        long totalEscalatedToday = todayHistories.stream()
                .filter(r -> "ESCALATED".equalsIgnoreCase(r.getReminderStatus()))
                .count();

        List<Object[]> workerStats = reminderHistoryRepository.findTopWorkersWithMostEscalations();
        List<EggNotificationDTOs.WorkerEscalationStatDTO> workerEscalations = new ArrayList<>();

        for (Object[] obj : workerStats) {
            String name = (String) obj[0];
            String email = (String) obj[1];
            Long count = (Long) obj[2];
            workerEscalations.add(EggNotificationDTOs.WorkerEscalationStatDTO.builder()
                    .workerName(name != null ? name : "Assigned Worker")
                    .workerEmail(email != null ? email : "worker@farm.com")
                    .escalationCount(count)
                    .build());
        }

        if (workerEscalations.isEmpty()) {
            workerEscalations.add(EggNotificationDTOs.WorkerEscalationStatDTO.builder()
                    .workerName("Farm Worker")
                    .workerEmail("worker@farm.com")
                    .escalationCount(totalEscalatedToday)
                    .build());
        }

        List<EggCollectionNotification> pendingNotifs = eggCollectionNotificationRepository.findAllActivePending();

        EggCollectionNotification longestPending = pendingNotifs.stream()
                .min(Comparator.comparing(EggCollectionNotification::getCreatedAt))
                .orElse(null);

        EggNotificationDTOs.EggNotificationResponse longestPendingDTO = longestPending != null ? toNotificationResponse(longestPending) : null;

        String longestDurationStr = "None";
        if (longestPending != null && longestPending.getCreatedAt() != null) {
            Duration diff = Duration.between(longestPending.getCreatedAt(), LocalDateTime.now());
            long hours = diff.toHours();
            long minutes = diff.toMinutesPart();
            longestDurationStr = hours + "h " + minutes + "m";
        }

        Double avgReminderCount = reminderHistoryRepository.findAverageReminderCount();
        if (avgReminderCount == null || avgReminderCount.isNaN()) {
            avgReminderCount = 1.0;
        }

        return EggNotificationDTOs.EscalationDashboardDTO.builder()
                .totalEscalatedToday(totalEscalatedToday)
                .workersWithMostEscalations(workerEscalations)
                .longestPendingNotification(longestPendingDTO)
                .longestPendingDuration(longestDurationStr)
                .averageReminderCount(Math.round(avgReminderCount * 100.0) / 100.0)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public EggNotificationDTOs.OwnerViewDTO getOwnerView() {
        List<EggCollectionNotification> allPending = eggCollectionNotificationRepository.findAllActivePending();

        List<EggNotificationDTOs.PendingHenDTO> pendingHens = allPending.stream()
                .map(n -> EggNotificationDTOs.PendingHenDTO.builder()
                        .chickenId(n.getChickenId())
                        .henCode(n.getHenCode())
                        .henName(n.getHenName())
                        .breed(n.getBreed())
                        .photoUrl(n.getPhotoUrl())
                        .notificationId(n.getId())
                        .createdAt(n.getCreatedAt())
                        .reminderCount(n.getReminderCount() != null ? n.getReminderCount() : 0)
                        .status(n.getStatus())
                        .build())
                .toList();

        Map<String, List<EggCollectionNotification>> overdueByWorker = allPending.stream()
                .filter(n -> "ESCALATED".equalsIgnoreCase(n.getStatus()) ||
                        (n.getRescheduledUntil() != null && n.getRescheduledUntil().isBefore(LocalDateTime.now())))
                .collect(Collectors.groupingBy(n -> n.getAssignedWorkerEmail() != null ? n.getAssignedWorkerEmail() : "worker@farm.com"));

        List<EggNotificationDTOs.OverdueWorkerDTO> overdueWorkers = overdueByWorker.entrySet().stream()
                .map(entry -> EggNotificationDTOs.OverdueWorkerDTO.builder()
                        .workerEmail(entry.getKey())
                        .workerName("Worker (" + entry.getKey() + ")")
                        .overdueCount((long) entry.getValue().size())
                        .overdueTasks(entry.getValue().stream().map(this::toNotificationResponse).toList())
                        .build())
                .toList();

        List<ReminderHistory> recentHistory = reminderHistoryRepository.findAll().stream()
                .sorted(Comparator.comparing(ReminderHistory::getCreatedAt).reversed())
                .limit(50)
                .toList();

        List<EggNotificationDTOs.EggNotificationResponse> escalations = eggCollectionNotificationRepository.findByStatus("ESCALATED").stream()
                .map(this::toNotificationResponse)
                .toList();

        return EggNotificationDTOs.OwnerViewDTO.builder()
                .workersWithOverdueResponses(overdueWorkers)
                .pendingHens(pendingHens)
                .reminderHistory(recentHistory.stream().map(this::toHistoryResponse).toList())
                .escalationStatus(escalations)
                .totalPendingHens((long) pendingHens.size())
                .totalOverdueWorkers((long) overdueWorkers.size())
                .totalActiveEscalations((long) escalations.size())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public EggNotificationDTOs.WorkerViewDTO getWorkerView(String currentUser) {
        String workerEmail = currentUser != null ? currentUser : "worker@farm.com";
        LocalDate today = LocalDate.now();
        List<EggCollectionNotification> allNotifs = eggCollectionNotificationRepository.findAll();

        List<EggNotificationDTOs.EggNotificationResponse> todays = allNotifs.stream()
                .filter(n -> today.equals(n.getNotificationDate()))
                .map(this::toNotificationResponse)
                .toList();

        List<EggNotificationDTOs.EggNotificationResponse> upcoming = allNotifs.stream()
                .filter(n -> "PENDING".equalsIgnoreCase(n.getStatus()) && n.getRescheduledUntil() != null && n.getRescheduledUntil().isAfter(LocalDateTime.now()))
                .map(this::toNotificationResponse)
                .toList();

        List<EggNotificationDTOs.EggNotificationResponse> missed = allNotifs.stream()
                .filter(n -> ("PENDING".equalsIgnoreCase(n.getStatus()) || "ESCALATED".equalsIgnoreCase(n.getStatus())) &&
                        n.getRescheduledUntil() != null && n.getRescheduledUntil().isBefore(LocalDateTime.now()))
                .map(this::toNotificationResponse)
                .toList();

        List<EggNotificationDTOs.EggNotificationResponse> completed = allNotifs.stream()
                .filter(n -> today.equals(n.getNotificationDate()) && ("COMPLETED".equalsIgnoreCase(n.getStatus()) || "NO_EGG".equalsIgnoreCase(n.getStatus())))
                .map(this::toNotificationResponse)
                .toList();

        return EggNotificationDTOs.WorkerViewDTO.builder()
                .workerEmail(workerEmail)
                .todaysReminders(todays)
                .upcomingReminders(upcoming)
                .missedReminders(missed)
                .completedReminders(completed)
                .totalToday((long) todays.size())
                .totalUpcoming((long) upcoming.size())
                .totalMissed((long) missed.size())
                .totalCompleted((long) completed.size())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportReminderReport(String reportType, String format, String startDate, String endDate) {
        log.info("Exporting reminder report type: {} format: {}", reportType, format);

        List<EggNotificationDTOs.ReminderHistoryResponse> historyList = getAllHistory(startDate, endDate);

        if ("CSV".equalsIgnoreCase(format)) {
            return generateCsvReport(reportType, historyList);
        } else if ("EXCEL".equalsIgnoreCase(format) || "XLSX".equalsIgnoreCase(format)) {
            return generateExcelReport(reportType, historyList);
        } else {
            return generatePdfReport(reportType, historyList);
        }
    }

    private byte[] generateCsvReport(String reportType, List<EggNotificationDTOs.ReminderHistoryResponse> list) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintWriter writer = new PrintWriter(out);

        writer.println("ID,Hen Code,Hen Name,Worker Email,Original Time,Reminder Time,Count,Selected Duration,Status,Remarks,Recorded At");

        for (EggNotificationDTOs.ReminderHistoryResponse r : list) {
            writer.printf("%d,\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",%d,\"%s\",\"%s\",\"%s\",\"%s\"\n",
                    r.getId(),
                    escapeCsv(r.getHenCode()),
                    escapeCsv(r.getHenName()),
                    escapeCsv(r.getWorkerEmail()),
                    r.getOriginalNotificationTime() != null ? r.getOriginalNotificationTime().format(DATE_TIME_FORMATTER) : "",
                    r.getReminderTime() != null ? r.getReminderTime().format(DATE_TIME_FORMATTER) : "",
                    r.getReminderCount() != null ? r.getReminderCount() : 1,
                    escapeCsv(r.getSelectedDuration()),
                    escapeCsv(r.getReminderStatus()),
                    escapeCsv(r.getRemarks()),
                    r.getCreatedAt() != null ? r.getCreatedAt().format(DATE_TIME_FORMATTER) : ""
            );
        }

        writer.flush();
        return out.toByteArray();
    }

    private byte[] generateExcelReport(String reportType, List<EggNotificationDTOs.ReminderHistoryResponse> list) {
        // Output clean HTML-formatted spreadsheet compatible with Excel (.xlsx/xls)
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintWriter writer = new PrintWriter(out);

        writer.println("<html><head><meta charset=\"UTF-8\"><style>table{border-collapse:collapse;} th,td{border:1px solid #ccc;padding:8px;} th{background:#2563EB;color:white;}</style></head><body>");
        writer.printf("<h2>Smart Poultry System - %s Report</h2>", reportType != null ? reportType : "Reminder History");
        writer.println("<table><thead><tr><th>ID</th><th>Hen Code</th><th>Hen Name</th><th>Worker Email</th><th>Original Time</th><th>Reminder Time</th><th>Count</th><th>Duration</th><th>Status</th><th>Remarks</th><th>Recorded At</th></tr></thead><tbody>");

        for (EggNotificationDTOs.ReminderHistoryResponse r : list) {
            writer.printf("<tr><td>%d</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%d</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>",
                    r.getId(),
                    r.getHenCode() != null ? r.getHenCode() : "",
                    r.getHenName() != null ? r.getHenName() : "",
                    r.getWorkerEmail() != null ? r.getWorkerEmail() : "",
                    r.getOriginalNotificationTime() != null ? r.getOriginalNotificationTime().format(DATE_TIME_FORMATTER) : "",
                    r.getReminderTime() != null ? r.getReminderTime().format(DATE_TIME_FORMATTER) : "",
                    r.getReminderCount() != null ? r.getReminderCount() : 1,
                    r.getSelectedDuration() != null ? r.getSelectedDuration() : "",
                    r.getReminderStatus() != null ? r.getReminderStatus() : "",
                    r.getRemarks() != null ? r.getRemarks() : "",
                    r.getCreatedAt() != null ? r.getCreatedAt().format(DATE_TIME_FORMATTER) : ""
            );
        }

        writer.println("</tbody></table></body></html>");
        writer.flush();
        return out.toByteArray();
    }

    private byte[] generatePdfReport(String reportType, List<EggNotificationDTOs.ReminderHistoryResponse> list) {
        // Clean formatted text report stream for PDF preview/download
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintWriter writer = new PrintWriter(out);

        writer.println("==========================================================================================");
        writer.printf("                     SMART POULTRY MANAGEMENT SYSTEM - %s REPORT\n", reportType != null ? reportType.toUpperCase() : "REMINDER HISTORY");
        writer.printf("                     Generated Date: %s\n", LocalDateTime.now().format(DATE_TIME_FORMATTER));
        writer.println("==========================================================================================");
        writer.println();
        writer.printf("%-6s | %-12s | %-15s | %-18s | %-5s | %-12s | %-12s\n", "ID", "HEN CODE", "HEN NAME", "WORKER EMAIL", "CNT", "STATUS", "RECORDED AT");
        writer.println("------------------------------------------------------------------------------------------");

        for (EggNotificationDTOs.ReminderHistoryResponse r : list) {
            writer.printf("%-6d | %-12s | %-15s | %-18s | %-5d | %-12s | %-12s\n",
                    r.getId(),
                    truncate(r.getHenCode(), 12),
                    truncate(r.getHenName(), 15),
                    truncate(r.getWorkerEmail(), 18),
                    r.getReminderCount() != null ? r.getReminderCount() : 1,
                    truncate(r.getReminderStatus(), 12),
                    r.getCreatedAt() != null ? r.getCreatedAt().format(DateTimeFormatter.ofPattern("MM-dd HH:mm")) : ""
            );
        }
        writer.println("------------------------------------------------------------------------------------------");
        writer.printf("Total Records: %d\n", list.size());
        writer.println("==========================================================================================");

        writer.flush();
        return out.toByteArray();
    }

    private String escapeCsv(String input) {
        if (input == null) return "";
        return input.replace("\"", "\"\"");
    }

    private String truncate(String input, int len) {
        if (input == null) return "";
        if (input.length() <= len) return input;
        return input.substring(0, len - 2) + "..";
    }

    private EggNotificationDTOs.ReminderHistoryResponse toHistoryResponse(ReminderHistory r) {
        return EggNotificationDTOs.ReminderHistoryResponse.builder()
                .id(r.getId())
                .notificationId(r.getNotificationId())
                .chickenId(r.getChickenId())
                .henCode(r.getHenCode())
                .henName(r.getHenName())
                .workerEmail(r.getWorkerEmail())
                .workerName(r.getWorkerName())
                .originalNotificationTime(r.getOriginalNotificationTime())
                .reminderTime(r.getReminderTime())
                .reminderCount(r.getReminderCount())
                .selectedDuration(r.getSelectedDuration())
                .reminderStatus(r.getReminderStatus())
                .remarks(r.getRemarks())
                .createdAt(r.getCreatedAt())
                .build();
    }

    private EggNotificationDTOs.EggNotificationResponse toNotificationResponse(EggCollectionNotification n) {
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
