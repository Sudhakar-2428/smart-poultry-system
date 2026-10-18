package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesAnalyticsResponse {
    // Top KPIs
    private Double totalRevenue;
    private Double chickenRevenue;
    private Double roosterRevenue;
    private Double chickRevenue;
    private Double eggRevenue;
    private Double pendingPayments;
    private Long totalCustomers;
    private Double estimatedProfit;
    private Boolean hasSufficientCostData;

    // Legacy fields for backward compatibility
    private Double todaySales;
    private Double salesByChicken;
    private Double salesByEggBatch;
    private Map<String, Double> salesByCustomer;
    private Map<String, Double> monthlySalesTrend;

    // Period Charts Analytics
    private String period; // "today", "week", "month"
    private List<String> chartLabels;
    private List<Double> chartValues;
    private Map<String, Double> productRevenueBreakdown;
    private Map<String, Long> productQuantityBreakdown;
    private Map<String, Double> paymentStatusAmounts;
    private Map<String, Long> paymentStatusCounts;
}
