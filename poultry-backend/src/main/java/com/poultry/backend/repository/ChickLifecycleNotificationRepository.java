package com.poultry.backend.repository;

import com.poultry.backend.entity.ChickLifecycleNotification;
import com.poultry.backend.entity.ChickLifecycleNotificationStatus;
import com.poultry.backend.entity.ChickLifecycleNotificationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChickLifecycleNotificationRepository extends JpaRepository<ChickLifecycleNotification, Long>, JpaSpecificationExecutor<ChickLifecycleNotification> {

    List<ChickLifecycleNotification> findByFarmIdAndStatusIn(Long farmId, List<ChickLifecycleNotificationStatus> statuses);

    List<ChickLifecycleNotification> findByNotificationTypeAndStatusIn(ChickLifecycleNotificationType type, List<ChickLifecycleNotificationStatus> statuses);

    Optional<ChickLifecycleNotification> findFirstByNotificationTypeAndHenIdAndStatusIn(
            ChickLifecycleNotificationType type, Long henId, List<ChickLifecycleNotificationStatus> statuses);

    Optional<ChickLifecycleNotification> findFirstByNotificationTypeAndChickIdAndStatusIn(
            ChickLifecycleNotificationType type, Long chickId, List<ChickLifecycleNotificationStatus> statuses);

    Optional<ChickLifecycleNotification> findFirstByNotificationTypeAndHatchBatchIdAndStatusIn(
            ChickLifecycleNotificationType type, Long hatchBatchId, List<ChickLifecycleNotificationStatus> statuses);

    List<ChickLifecycleNotification> findByHenIdAndNotificationTypeAndStatus(Long henId, ChickLifecycleNotificationType type, ChickLifecycleNotificationStatus status);

    List<ChickLifecycleNotification> findByChickIdAndNotificationTypeAndStatus(Long chickId, ChickLifecycleNotificationType type, ChickLifecycleNotificationStatus status);

    List<ChickLifecycleNotification> findByHatchBatchIdAndNotificationTypeAndStatus(Long hatchBatchId, ChickLifecycleNotificationType type, ChickLifecycleNotificationStatus status);
}
