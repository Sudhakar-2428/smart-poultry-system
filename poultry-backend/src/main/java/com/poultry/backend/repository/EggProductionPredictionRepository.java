package com.poultry.backend.repository;

import com.poultry.backend.entity.EggProductionPrediction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface EggProductionPredictionRepository extends JpaRepository<EggProductionPrediction, Long> {

    Optional<EggProductionPrediction> findFirstByPredictionDateOrderByCreatedAtDesc(LocalDate predictionDate);

    Optional<EggProductionPrediction> findFirstByOrderByCreatedAtDesc();
}
