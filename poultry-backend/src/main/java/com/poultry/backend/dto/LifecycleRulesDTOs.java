package com.poultry.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

public class LifecycleRulesDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FarmLifecycleRulesResponse {
        private Long farmId;
        private Integer eggIncubationDays;
        private Integer hatchingAutoCompletionDays;
        private Integer chickSeparationDays;
        private Integer genderIdentificationDays;
        private Integer pairingToEggLayingDays;
        private Integer naturalHatchingEggThreshold;
        private Integer brooderDays;
        private Integer chickGrowthDays;
        private Integer adultTransitionDays;
        private Integer minimumPairingAgeDays;
        private Integer feedStarterGrams;
        private Integer feedGrowerGrams;
        private Integer feedLayerGrams;
        private Integer feedBreederGrams;
        private Integer feedRoosterGrams;
        private LocalDateTime updatedAt;
        private String updatedBy;
        private Boolean isEditable;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateFarmLifecycleRulesRequest {

        @NotNull(message = "Egg Incubation Period is required")
        @Min(value = 1, message = "Egg Incubation Period must be between 1 and 60 days")
        @Max(value = 60, message = "Egg Incubation Period must be between 1 and 60 days")
        private Integer eggIncubationDays;

        @NotNull(message = "Hatching Auto-Completion is required")
        @Min(value = 1, message = "Hatching Auto-Completion must be between 1 and 90 days")
        @Max(value = 90, message = "Hatching Auto-Completion must be between 1 and 90 days")
        private Integer hatchingAutoCompletionDays;

        @NotNull(message = "Chick Separation Eligibility is required")
        @Min(value = 1, message = "Chick Separation Eligibility must be between 1 and 365 days")
        @Max(value = 365, message = "Chick Separation Eligibility must be between 1 and 365 days")
        private Integer chickSeparationDays;

        @NotNull(message = "Gender Identification Eligibility is required")
        @Min(value = 1, message = "Gender Identification Eligibility must be between 1 and 365 days")
        @Max(value = 365, message = "Gender Identification Eligibility must be between 1 and 365 days")
        private Integer genderIdentificationDays;

        @NotNull(message = "Pairing to Egg Laying Waiting Period is required")
        @Min(value = 0, message = "Pairing to Egg Laying Waiting Period must be between 0 and 30 days")
        @Max(value = 30, message = "Pairing to Egg Laying Waiting Period must be between 0 and 30 days")
        private Integer pairingToEggLayingDays;

        @NotNull(message = "Natural Hatching Egg Threshold is required")
        @Min(value = 1, message = "Natural Hatching Egg Threshold must be between 1 and 100 eggs")
        @Max(value = 100, message = "Natural Hatching Egg Threshold must be between 1 and 100 eggs")
        private Integer naturalHatchingEggThreshold;

        @NotNull(message = "Brooder Period is required")
        @Min(value = 1, message = "Brooder Period must be between 1 and 90 days")
        @Max(value = 90, message = "Brooder Period must be between 1 and 90 days")
        private Integer brooderDays;

        @NotNull(message = "Chick Growth Period is required")
        @Min(value = 1, message = "Chick Growth Period must be between 1 and 730 days")
        @Max(value = 730, message = "Chick Growth Period must be between 1 and 730 days")
        private Integer chickGrowthDays;

        @NotNull(message = "Adult Transition Age is required")
        @Min(value = 1, message = "Adult Transition Age must be between 1 and 730 days")
        @Max(value = 730, message = "Adult Transition Age must be between 1 and 730 days")
        private Integer adultTransitionDays;

        @NotNull(message = "Minimum Pairing Age is required")
        @Min(value = 1, message = "Minimum Pairing Age must be between 1 and 1000 days")
        @Max(value = 1000, message = "Minimum Pairing Age must be between 1 and 1000 days")
        private Integer minimumPairingAgeDays;

        @NotNull(message = "Chick Starter feed allocation is required")
        @Min(value = 1, message = "Chick Starter feed allocation must be at least 1 g/day")
        @Max(value = 5000, message = "Chick Starter feed allocation must be within 5000 g/day")
        private Integer feedStarterGrams;

        @NotNull(message = "Grower Feed allocation is required")
        @Min(value = 1, message = "Grower Feed allocation must be at least 1 g/day")
        @Max(value = 5000, message = "Grower Feed allocation must be within 5000 g/day")
        private Integer feedGrowerGrams;

        @NotNull(message = "Layer Feed allocation is required")
        @Min(value = 1, message = "Layer Feed allocation must be at least 1 g/day")
        @Max(value = 5000, message = "Layer Feed allocation must be within 5000 g/day")
        private Integer feedLayerGrams;

        @NotNull(message = "Breeder Feed allocation is required")
        @Min(value = 1, message = "Breeder Feed allocation must be at least 1 g/day")
        @Max(value = 5000, message = "Breeder Feed allocation must be within 5000 g/day")
        private Integer feedBreederGrams;

        @NotNull(message = "Rooster Feed allocation is required")
        @Min(value = 1, message = "Rooster Feed allocation must be at least 1 g/day")
        @Max(value = 5000, message = "Rooster Feed allocation must be within 5000 g/day")
        private Integer feedRoosterGrams;
    }
}
