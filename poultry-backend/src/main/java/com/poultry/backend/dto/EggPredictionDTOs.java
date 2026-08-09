package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

public class EggPredictionDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PredictiveAnalyticsDTO {
        private Integer expectedEggsToday;
        private Double todayConfidence;
        private Integer expectedEggsThisWeek;
        private Double weekConfidence;
        private Integer expectedEggsThisMonth;
        private Double monthConfidence;
        private Integer estimatedMonthlyProduction;
        private String productionTrend; // UPWARD, STABLE, DECLINING
        private Double collectionEfficiency;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HenPerformanceRankDTO {
        private Integer rank;
        private Long chickenId;
        private String henCode;
        private String henName;
        private String breed;
        private String photoUrl;
        private Double avgEggsPerDay;
        private Double avgEggsPerWeek;
        private Double avgEggsPerMonth;
        private Integer longestLayingStreakDays;
        private Integer missedCollectionDays;
        private Double productivityScore; // 0-100
        private String performanceBadge; // Elite Layer, High Producer, Moderate, Underperforming
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerProductivityInsightDTO {
        private Integer rank;
        private String workerName;
        private String workerEmail;
        private Double averageResponseTimeMinutes;
        private Double averageCollectionTimeMinutes;
        private Double completionPercentage;
        private Double accuracyRate;
        private Double dailyProductivityScore;
        private Double weeklyProductivityScore;
        private String workerBadge; // Master Collector, Fast Responder, Efficient, Needs Focus
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BreedPerformanceDTO {
        private String breedName;
        private Long totalHens;
        private Integer totalEggsCollected;
        private Double avgEggsPerHen;
        private Double productivityScore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FarmProductivityDashboardDTO {
        private PredictiveAnalyticsDTO predictiveAnalytics;
        private String bestPerformingBreed;
        private HenPerformanceRankDTO bestPerformingHen;
        private WorkerProductivityInsightDTO bestPerformingWorker;
        private String highestEggProductionDay;
        private Integer highestEggCount;
        private String lowestEggProductionDay;
        private Integer lowestEggCount;
        private Double averageDailyProduction;
        private Double productionConsistencyScore; // 0-100
        private List<HenPerformanceRankDTO> topHenRankings;
        private List<WorkerProductivityInsightDTO> workerLeaderboard;
        private List<BreedPerformanceDTO> breedComparison;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SmartRecommendationDTO {
        private Long id;
        private String category; // FEED, HEALTH, WORKER, BREED, PRODUCTION
        private String priority; // HIGH, MEDIUM, LOW
        private String title;
        private String description;
        private String targetEntityCode;
        private String actionUrl;
    }
}
