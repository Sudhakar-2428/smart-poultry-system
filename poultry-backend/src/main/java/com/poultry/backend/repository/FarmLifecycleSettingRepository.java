package com.poultry.backend.repository;

import com.poultry.backend.entity.FarmLifecycleSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FarmLifecycleSettingRepository extends JpaRepository<FarmLifecycleSetting, Long> {
    Optional<FarmLifecycleSetting> findByFarmId(Long farmId);
    boolean existsByFarmId(Long farmId);
}
