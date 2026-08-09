package com.poultry.backend.service;

import com.poultry.backend.dto.EggPredictionDTOs;

import java.util.List;

public interface EggPerformancePredictionService {

    EggPredictionDTOs.PredictiveAnalyticsDTO getPredictiveAnalytics();

    List<EggPredictionDTOs.HenPerformanceRankDTO> getHenRankings();

    List<EggPredictionDTOs.WorkerProductivityInsightDTO> getWorkerInsights();

    EggPredictionDTOs.FarmProductivityDashboardDTO getFarmProductivityDashboard();

    List<EggPredictionDTOs.SmartRecommendationDTO> getSmartRecommendations();

    byte[] exportPredictionReport(String reportType, String format);
}
