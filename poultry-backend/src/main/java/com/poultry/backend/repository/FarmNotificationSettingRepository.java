package com.poultry.backend.repository;

import com.poultry.backend.entity.FarmNotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FarmNotificationSettingRepository extends JpaRepository<FarmNotificationSetting, Long> {
    Optional<FarmNotificationSetting> findByFarmId(Long farmId);
    boolean existsByFarmId(Long farmId);
}
