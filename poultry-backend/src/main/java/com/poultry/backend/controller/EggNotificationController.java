package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.EggNotificationDTOs;
import com.poultry.backend.dto.NotificationAnalyticsDTOs;
import com.poultry.backend.service.EggNotificationService;
import com.poultry.backend.service.NotificationAnalyticsService;
import com.poultry.backend.service.ReminderHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import com.poultry.backend.dto.EggPredictionDTOs;
import com.poultry.backend.service.EggPerformancePredictionService;

@Slf4j
@RestController
@RequestMapping({"/api/v1/egg-notifications", "/egg-notifications"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Smart Egg Collection Notification & Analytics", description = "Endpoints for notifications, YES/NO/reschedule actions, audit histories, timelines, advanced analytics, predictions, owner dashboards, and reports")
public class EggNotificationController {

    private final EggNotificationService eggNotificationService;
    private final ReminderHistoryService reminderHistoryService;
    private final NotificationAnalyticsService notificationAnalyticsService;
    private final EggPerformancePredictionService eggPerformancePredictionService;

    @GetMapping("/pending")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get active pending egg notifications", description = "Retrieves active pending egg collection notifications for floating popups and notification center.")
    public ResponseEntity<ApiResponse<List<EggNotificationDTOs.EggNotificationResponse>>> getActivePendingNotifications() {
        log.info("REST request to fetch active pending egg notifications");
        List<EggNotificationDTOs.EggNotificationResponse> list = eggNotificationService.getActivePendingNotifications();
        return ResponseEntity.ok(ApiResponse.success(list, "Active pending egg notifications retrieved successfully"));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List egg notifications by status", description = "Retrieves egg collection notifications by status filter (PENDING, COMPLETED, NO_EGG, ESCALATED, OVERDUE).")
    public ResponseEntity<ApiResponse<List<EggNotificationDTOs.EggNotificationResponse>>> getNotificationsByStatus(
            @RequestParam(required = false) String status) {
        log.info("REST request to fetch egg notifications for status: {}", status);
        List<EggNotificationDTOs.EggNotificationResponse> list = eggNotificationService.getNotificationsByStatus(status);
        return ResponseEntity.ok(ApiResponse.success(list, "Egg notifications retrieved successfully"));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Confirm YES egg laying response", description = "Confirms healthy/broken/damaged egg collection for a hen and updates counts & timeline.")
    public ResponseEntity<ApiResponse<EggNotificationDTOs.EggNotificationResponse>> confirmEggCollection(
            @PathVariable String id,
            @Valid @RequestBody EggNotificationDTOs.ConfirmEggCollectionRequest request,
            Authentication authentication) {
        String currentUser = authentication != null ? authentication.getName() : "User";
        log.info("REST request YES response for notification ID / Hen: {} by user: {}", id, currentUser);
        EggNotificationDTOs.EggNotificationResponse response;
        if (id != null && id.matches("\\d+")) {
            response = eggNotificationService.confirmEggCollection(Long.parseLong(id), request, currentUser);
        } else {
            response = eggNotificationService.confirmEggCollectionByIdentifier(id, request, currentUser);
        }
        return ResponseEntity.ok(ApiResponse.success(response, "Egg collection confirmed successfully"));
    }

    @PostMapping("/{id}/no-egg")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Record NO egg response with reason", description = "Stores reason (No Egg Today, Brooding, Sick, Stress, Low Feed Intake, Other) for no egg laid.")
    public ResponseEntity<ApiResponse<EggNotificationDTOs.EggNotificationResponse>> recordNoEgg(
            @PathVariable String id,
            @Valid @RequestBody EggNotificationDTOs.NoEggReasonRequest request,
            Authentication authentication) {
        String currentUser = authentication != null ? authentication.getName() : "User";
        log.info("REST request NO response for notification ID / Hen: {} by user: {}", id, currentUser);
        EggNotificationDTOs.EggNotificationResponse response;
        if (id != null && id.matches("\\d+")) {
            response = eggNotificationService.recordNoEgg(Long.parseLong(id), request, currentUser);
        } else {
            response = eggNotificationService.recordNoEggByIdentifier(id, request, currentUser);
        }
        return ResponseEntity.ok(ApiResponse.success(response, "No-egg response recorded successfully"));
    }

    @PostMapping("/{id}/reschedule")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Reschedule STILL NOT NOW notification", description = "Reschedules reminder for selected duration (30m, 1h, 2h, 3h, 4h, 5h).")
    public ResponseEntity<ApiResponse<EggNotificationDTOs.EggNotificationResponse>> rescheduleNotification(
            @PathVariable String id,
            @Valid @RequestBody EggNotificationDTOs.RescheduleNotificationRequest request,
            Authentication authentication) {
        String currentUser = authentication != null ? authentication.getName() : "User";
        log.info("REST request STILL NOT NOW reschedule for notification ID / Hen: {} by user: {}", id, currentUser);
        EggNotificationDTOs.EggNotificationResponse response;
        if (id != null && id.matches("\\d+")) {
            response = eggNotificationService.rescheduleNotification(Long.parseLong(id), request, currentUser);
        } else {
            response = eggNotificationService.rescheduleNotificationByIdentifier(id, request, currentUser);
        }
        return ResponseEntity.ok(ApiResponse.success(response, "Notification rescheduled successfully"));
    }

    @PostMapping("/trigger-08am")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Trigger 08:00 AM notifications job", description = "Manually trigger 08:00 AM egg collection notifications job.")
    public ResponseEntity<ApiResponse<String>> trigger08AMNotifications() {
        log.info("REST request to manually trigger 08:00 AM notifications job");
        eggNotificationService.triggerDaily08AMNotifications();
        return ResponseEntity.ok(ApiResponse.success("08:00 AM notifications job triggered successfully", "Triggered"));
    }

    @PostMapping("/trigger-06pm-escalation")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Trigger 06:00 PM escalation job", description = "Manually trigger 06:00 PM escalation job.")
    public ResponseEntity<ApiResponse<String>> trigger06PMEscalation() {
        log.info("REST request to manually trigger 06:00 PM escalation job");
        eggNotificationService.process06PMEscalation();
        return ResponseEntity.ok(ApiResponse.success("06:00 PM escalation job triggered successfully", "Triggered"));
    }

    @GetMapping("/reports")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get egg collection notification reports", description = "Retrieves egg collection notification reports and statistics.")
    public ResponseEntity<ApiResponse<EggNotificationDTOs.EggNotificationReportDTO>> getNotificationReport(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        log.info("REST request to fetch egg notification report");
        EggNotificationDTOs.EggNotificationReportDTO report = eggNotificationService.getNotificationReport(status, startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(report, "Egg notification report generated successfully"));
    }

    @GetMapping("/history")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get complete reminder history", description = "Retrieves complete reminder history audit logs with optional date filtering.")
    public ResponseEntity<ApiResponse<List<EggNotificationDTOs.ReminderHistoryResponse>>> getReminderHistory(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        log.info("REST request to fetch reminder history");
        List<EggNotificationDTOs.ReminderHistoryResponse> history = reminderHistoryService.getAllHistory(startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(history, "Reminder history retrieved successfully"));
    }

    @GetMapping("/escalation-dashboard")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get escalation dashboard widget metrics", description = "Retrieves metrics for total escalated today, worker escalations breakdown, longest pending notification, and average reminder count.")
    public ResponseEntity<ApiResponse<EggNotificationDTOs.EscalationDashboardDTO>> getEscalationDashboard() {
        log.info("REST request to fetch escalation dashboard metrics");
        EggNotificationDTOs.EscalationDashboardDTO dashboard = reminderHistoryService.getEscalationDashboard();
        return ResponseEntity.ok(ApiResponse.success(dashboard, "Escalation dashboard metrics retrieved successfully"));
    }

    @GetMapping("/owner-view")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get owner view data", description = "Retrieves owner view metrics including overdue workers, pending hens, reminder history, and escalation status.")
    public ResponseEntity<ApiResponse<EggNotificationDTOs.OwnerViewDTO>> getOwnerView() {
        log.info("REST request to fetch owner view data");
        EggNotificationDTOs.OwnerViewDTO ownerView = reminderHistoryService.getOwnerView();
        return ResponseEntity.ok(ApiResponse.success(ownerView, "Owner view data retrieved successfully"));
    }

    @GetMapping("/worker-view")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get worker view data", description = "Retrieves worker view metrics for today's reminders, upcoming, missed, and completed reminders.")
    public ResponseEntity<ApiResponse<EggNotificationDTOs.WorkerViewDTO>> getWorkerView(Authentication authentication) {
        String currentUser = authentication != null ? authentication.getName() : "worker@farm.com";
        log.info("REST request to fetch worker view data for user: {}", currentUser);
        EggNotificationDTOs.WorkerViewDTO workerView = reminderHistoryService.getWorkerView(currentUser);
        return ResponseEntity.ok(ApiResponse.success(workerView, "Worker view data retrieved successfully"));
    }

    @GetMapping("/reports/export")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Export reminder & escalation reports", description = "Exports reminder reports in PDF, Excel (.xlsx), or CSV format.")
    public ResponseEntity<byte[]> exportReminderReport(
            @RequestParam(defaultValue = "Reminder History") String reportType,
            @RequestParam(defaultValue = "CSV") String format,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {

        log.info("REST request to export reminder report type: {} format: {}", reportType, format);
        byte[] fileBytes = reminderHistoryService.exportReminderReport(reportType, format, startDate, endDate);

        String filename = "reminder_report_" + System.currentTimeMillis();
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;

        if ("PDF".equalsIgnoreCase(format)) {
            filename += ".pdf";
            mediaType = MediaType.APPLICATION_PDF;
        } else if ("EXCEL".equalsIgnoreCase(format) || "XLSX".equalsIgnoreCase(format)) {
            filename += ".xls";
            mediaType = MediaType.parseMediaType("application/vnd.ms-excel");
        } else {
            filename += ".csv";
            mediaType = MediaType.parseMediaType("text/csv");
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(mediaType)
                .body(fileBytes);
    }

    // =========================================================================
    // NEW ENDPOINTS: Notification History Audit & Advanced Analytics Module
    // =========================================================================

    @PostMapping("/{id}/open-event")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Record notification first open event", description = "Records first open timestamp and logs OPENED audit event.")
    public ResponseEntity<ApiResponse<String>> recordOpenEvent(@PathVariable Long id, Authentication authentication) {
        String currentUser = authentication != null ? authentication.getName() : "Worker";
        log.info("REST request to record open event for notification ID: {} by user: {}", id, currentUser);
        notificationAnalyticsService.recordOpenEvent(id, currentUser);
        return ResponseEntity.ok(ApiResponse.success("Open event recorded successfully", "Recorded"));
    }

    @GetMapping("/audit-history")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get notification history audit logs", description = "Retrieves notification history audit records with multi-criteria filtering.")
    public ResponseEntity<ApiResponse<List<NotificationAnalyticsDTOs.NotificationHistoryItemDTO>>> getNotificationAuditHistory(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String workerEmail,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer reminderCount,
            @RequestParam(required = false) Boolean escalated,
            @RequestParam(required = false) String breed) {

        log.info("REST request to fetch notification audit history. Query: {} Status: {}", query, status);
        NotificationAnalyticsDTOs.FilterRequestDTO filter = NotificationAnalyticsDTOs.FilterRequestDTO.builder()
                .query(query)
                .startDate(startDate)
                .endDate(endDate)
                .workerEmail(workerEmail)
                .status(status)
                .reminderCount(reminderCount)
                .escalated(escalated)
                .breed(breed)
                .build();

        List<NotificationAnalyticsDTOs.NotificationHistoryItemDTO> list = notificationAnalyticsService.getNotificationHistory(filter);
        return ResponseEntity.ok(ApiResponse.success(list, "Notification audit history retrieved successfully"));
    }

    @GetMapping("/{id}/timeline-audit")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get notification chronological activity timeline", description = "Retrieves step-by-step activity timeline with timestamps for a notification.")
    public ResponseEntity<ApiResponse<List<NotificationAnalyticsDTOs.NotificationTimelineEventDTO>>> getNotificationTimelineAudit(@PathVariable Long id) {
        log.info("REST request to fetch timeline audit for notification ID: {}", id);
        List<NotificationAnalyticsDTOs.NotificationTimelineEventDTO> timeline = notificationAnalyticsService.getNotificationTimeline(id);
        return ResponseEntity.ok(ApiResponse.success(timeline, "Notification timeline audit retrieved successfully"));
    }

    @GetMapping("/advanced-analytics")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get 9 advanced egg collection analytics metrics", description = "Retrieves avg response time, fastest/slowest worker, escalation %, completion rates, and success rates.")
    public ResponseEntity<ApiResponse<NotificationAnalyticsDTOs.AdvancedAnalyticsSummaryDTO>> getAdvancedAnalytics(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {

        log.info("REST request to fetch advanced egg collection analytics");
        NotificationAnalyticsDTOs.AdvancedAnalyticsSummaryDTO analytics = notificationAnalyticsService.getAdvancedAnalytics(startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(analytics, "Advanced analytics metrics retrieved successfully"));
    }

    @GetMapping("/owner-analytics-dashboard")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get owner analytics dashboard data", description = "Retrieves metrics, trends, worker performance rankings, and 7x24 hour notification heatmap matrix.")
    public ResponseEntity<ApiResponse<NotificationAnalyticsDTOs.OwnerAnalyticsDashboardDTO>> getOwnerAnalyticsDashboard(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {

        log.info("REST request to fetch owner analytics dashboard");
        NotificationAnalyticsDTOs.OwnerAnalyticsDashboardDTO dashboard = notificationAnalyticsService.getOwnerAnalyticsDashboard(startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(dashboard, "Owner analytics dashboard data retrieved successfully"));
    }

    @GetMapping("/analytics-reports/export")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Export notification audit & analytics reports", description = "Exports reports in PDF, Excel (.xlsx), or CSV format.")
    public ResponseEntity<byte[]> exportAnalyticsReport(
            @RequestParam(defaultValue = "Notification Audit Report") String reportType,
            @RequestParam(defaultValue = "CSV") String format,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String workerEmail,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String breed) {

        log.info("REST request to export analytics report type: {} format: {}", reportType, format);
        NotificationAnalyticsDTOs.FilterRequestDTO filter = NotificationAnalyticsDTOs.FilterRequestDTO.builder()
                .query(query)
                .startDate(startDate)
                .endDate(endDate)
                .workerEmail(workerEmail)
                .status(status)
                .breed(breed)
                .build();

        byte[] fileBytes = notificationAnalyticsService.exportAnalyticsReport(reportType, format, filter);

        String filename = "analytics_report_" + System.currentTimeMillis();
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;

        if ("PDF".equalsIgnoreCase(format)) {
            filename += ".pdf";
            mediaType = MediaType.APPLICATION_PDF;
        } else if ("EXCEL".equalsIgnoreCase(format) || "XLSX".equalsIgnoreCase(format)) {
            filename += ".xls";
            mediaType = MediaType.parseMediaType("application/vnd.ms-excel");
        } else {
            filename += ".csv";
            mediaType = MediaType.parseMediaType("text/csv");
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(mediaType)
                .body(fileBytes);
    }

    // =========================================================================
    // NEW ENDPOINTS: Egg Collection Performance Prediction & Productivity Module
    // =========================================================================

    @GetMapping("/predictive-analytics")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get egg collection predictions", description = "Retrieves live forecast for today, week, month, estimated monthly production, collection efficiency, and confidence values.")
    public ResponseEntity<ApiResponse<EggPredictionDTOs.PredictiveAnalyticsDTO>> getPredictiveAnalytics() {
        log.info("REST request to fetch egg collection predictive analytics");
        EggPredictionDTOs.PredictiveAnalyticsDTO dto = eggPerformancePredictionService.getPredictiveAnalytics();
        return ResponseEntity.ok(ApiResponse.success(dto, "Predictive analytics retrieved successfully"));
    }

    @GetMapping("/hen-rankings")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get hen performance rankings", description = "Retrieves hen productivity rankings based on avg eggs per day/week/month, streaks, missed days, and scores.")
    public ResponseEntity<ApiResponse<List<EggPredictionDTOs.HenPerformanceRankDTO>>> getHenRankings() {
        log.info("REST request to fetch hen performance rankings");
        List<EggPredictionDTOs.HenPerformanceRankDTO> list = eggPerformancePredictionService.getHenRankings();
        return ResponseEntity.ok(ApiResponse.success(list, "Hen performance rankings retrieved successfully"));
    }

    @GetMapping("/worker-insights")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get worker productivity insights", description = "Retrieves worker response time, collection time, completion %, accuracy rate, and leaderboard rankings.")
    public ResponseEntity<ApiResponse<List<EggPredictionDTOs.WorkerProductivityInsightDTO>>> getWorkerInsights() {
        log.info("REST request to fetch worker productivity insights");
        List<EggPredictionDTOs.WorkerProductivityInsightDTO> list = eggPerformancePredictionService.getWorkerInsights();
        return ResponseEntity.ok(ApiResponse.success(list, "Worker productivity insights retrieved successfully"));
    }

    @GetMapping("/farm-productivity-dashboard")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get farm productivity dashboard data", description = "Retrieves best breed, best hen, best worker, peak days, average production, and consistency score.")
    public ResponseEntity<ApiResponse<EggPredictionDTOs.FarmProductivityDashboardDTO>> getFarmProductivityDashboard() {
        log.info("REST request to fetch farm productivity dashboard");
        EggPredictionDTOs.FarmProductivityDashboardDTO dashboard = eggPerformancePredictionService.getFarmProductivityDashboard();
        return ResponseEntity.ok(ApiResponse.success(dashboard, "Farm productivity dashboard retrieved successfully"));
    }

    @GetMapping("/recommendations")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get smart AI recommendations", description = "Retrieves automated farm recommendations for feed adjustments, health checks, shift reviews, and breed monitoring.")
    public ResponseEntity<ApiResponse<List<EggPredictionDTOs.SmartRecommendationDTO>>> getSmartRecommendations() {
        log.info("REST request to fetch smart recommendations");
        List<EggPredictionDTOs.SmartRecommendationDTO> list = eggPerformancePredictionService.getSmartRecommendations();
        return ResponseEntity.ok(ApiResponse.success(list, "Smart recommendations retrieved successfully"));
    }

    @GetMapping("/predictions/reports/export")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Export productivity prediction reports", description = "Exports productivity, hen performance, breed performance, worker productivity, or forecast reports in PDF, Excel, or CSV format.")
    public ResponseEntity<byte[]> exportPredictionReport(
            @RequestParam(defaultValue = "Productivity Report") String reportType,
            @RequestParam(defaultValue = "CSV") String format) {

        log.info("REST request to export prediction report type: {} format: {}", reportType, format);
        byte[] fileBytes = eggPerformancePredictionService.exportPredictionReport(reportType, format);

        String filename = "productivity_prediction_report_" + System.currentTimeMillis();
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;

        if ("PDF".equalsIgnoreCase(format)) {
            filename += ".pdf";
            mediaType = MediaType.APPLICATION_PDF;
        } else if ("EXCEL".equalsIgnoreCase(format) || "XLSX".equalsIgnoreCase(format)) {
            filename += ".xls";
            mediaType = MediaType.parseMediaType("application/vnd.ms-excel");
        } else {
            filename += ".csv";
            mediaType = MediaType.parseMediaType("text/csv");
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(mediaType)
                .body(fileBytes);
    }
}
