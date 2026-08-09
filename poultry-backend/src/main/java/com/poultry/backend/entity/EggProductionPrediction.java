package com.poultry.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "egg_production_predictions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EggProductionPrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "prediction_date", nullable = false)
    private LocalDate predictionDate;

    @Column(name = "predicted_eggs_today", nullable = false)
    private Integer predictedEggsToday;

    @Column(name = "today_confidence", nullable = false)
    private Double todayConfidence;

    @Column(name = "predicted_eggs_week", nullable = false)
    private Integer predictedEggsWeek;

    @Column(name = "week_confidence", nullable = false)
    private Double weekConfidence;

    @Column(name = "predicted_eggs_month", nullable = false)
    private Integer predictedEggsMonth;

    @Column(name = "month_confidence", nullable = false)
    private Double monthConfidence;

    @Column(name = "estimated_monthly_production", nullable = false)
    private Integer estimatedMonthlyProduction;

    @Column(name = "production_trend", nullable = false, length = 50)
    private String productionTrend; // UPWARD, STABLE, DECLINING

    @Column(name = "collection_efficiency", nullable = false)
    private Double collectionEfficiency;

    @Column(name = "best_breed", length = 100)
    private String bestBreed;

    @Column(name = "best_hen_code", length = 50)
    private String bestHenCode;

    @Column(name = "best_worker_email", length = 100)
    private String bestWorkerEmail;

    @Column(name = "consistency_score", nullable = false)
    private Double consistencyScore;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
