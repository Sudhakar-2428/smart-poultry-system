package com.poultry.backend.repository;

import com.poultry.backend.entity.ReminderHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ReminderHistoryRepository extends JpaRepository<ReminderHistory, Long> {

    List<ReminderHistory> findByNotificationIdOrderByCreatedAtDesc(Long notificationId);

    List<ReminderHistory> findByChickenIdOrderByCreatedAtDesc(Long chickenId);

    List<ReminderHistory> findByWorkerEmailOrderByCreatedAtDesc(String workerEmail);

    List<ReminderHistory> findByReminderStatus(String reminderStatus);

    @Query("SELECT r FROM ReminderHistory r WHERE r.createdAt >= :startDateTime AND r.createdAt <= :endDateTime ORDER BY r.createdAt DESC")
    List<ReminderHistory> findByCreatedAtBetweenOrderByCreatedAtDesc(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endDateTime") LocalDateTime endDateTime);

    @Query("SELECT r.workerName AS workerName, r.workerEmail AS workerEmail, COUNT(r) AS escalationCount " +
           "FROM ReminderHistory r WHERE r.reminderStatus = 'ESCALATED' " +
           "GROUP BY r.workerName, r.workerEmail ORDER BY COUNT(r) DESC")
    List<Object[]> findTopWorkersWithMostEscalations();

    @Query("SELECT AVG(r.reminderCount) FROM ReminderHistory r")
    Double findAverageReminderCount();
}
