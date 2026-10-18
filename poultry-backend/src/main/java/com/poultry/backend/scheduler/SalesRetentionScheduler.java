package com.poultry.backend.scheduler;

import com.poultry.backend.service.SalesService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class SalesRetentionScheduler {

    private final SalesService salesService;

    /**
     * Executes 1-year data retention policy cleanup for sales records.
     * Scheduled daily at 02:00 AM.
     */
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")
    public void executeSalesHistoryRetentionCleanup() {
        LocalDate cutoff = LocalDate.now().minusYears(1);
        log.info("RETENTION_SCHEDULER: Starting 1-year sales retention cleanup check (Cutoff date: {})...", cutoff);
        try {
            int purged = salesService.cleanupExpiredSalesRecords(cutoff);
            log.info("RETENTION_SCHEDULER: Completed sales retention check. Purged {} record(s) older than 1 year.", purged);
        } catch (Exception e) {
            log.error("RETENTION_SCHEDULER: Error during sales retention cleanup: {}", e.getMessage(), e);
        }
    }
}
