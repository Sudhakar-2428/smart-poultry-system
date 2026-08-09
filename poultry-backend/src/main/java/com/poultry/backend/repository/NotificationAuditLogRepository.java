package com.poultry.backend.repository;

import com.poultry.backend.entity.NotificationAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface NotificationAuditLogRepository extends JpaRepository<NotificationAuditLog, Long> {

    List<NotificationAuditLog> findByNotificationIdOrderByEventTimestampAsc(Long notificationId);

    List<NotificationAuditLog> findByChickenIdOrderByEventTimestampDesc(Long chickenId);

    List<NotificationAuditLog> findByWorkerEmailOrderByEventTimestampDesc(String workerEmail);

    @Query("SELECT n FROM NotificationAuditLog n WHERE n.eventTimestamp >= :start AND n.eventTimestamp <= :end ORDER BY n.eventTimestamp DESC")
    List<NotificationAuditLog> findByEventTimestampBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}
