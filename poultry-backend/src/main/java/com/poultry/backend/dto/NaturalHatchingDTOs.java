package com.poultry.backend.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

public class NaturalHatchingDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecordChicksBornRequest {
        @NotNull(message = "Number of chicks born is required")
        @Min(value = 1, message = "Chicks count must be at least 1")
        private Integer count;

        private LocalDate hatchDate;
        private String notes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MarkHenLeftRequest {
        private String notes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompleteHatchingRequest {
        private String reason;
        private String notes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EligibleHenHatchingResponse {
        private Long henId;
        private String henCode;
        private String henName;
        private String breed;
        private String henStatus;
        private Long pairedRoosterId;
        private String pairedRoosterCode;
        private String pairedRoosterName;
        private String pairedRoosterBreed;
        private String pairingStatus;
        private Integer totalEggsCollected;
        private Integer damagedEggs;
        private Integer notDamagedEggs;
        private Integer eligibleEggsAvailable;
        private Integer eggsNotKept;
        private LocalDate latestEggCollectionDate;
        private Boolean hasActiveHatchingBatch;
        private Long activeHatchingBatchId;
        private String activeHatchingBatchCode;
        private LocalDate suggestedStartDate;
        private LocalDate suggestedExpectedHatchDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StartNaturalHatchingRequest {
        @NotNull(message = "Mother Hen ID is required")
        private Long henId;

        @NotNull(message = "Eggs kept for hatching is required")
        @Min(value = 1, message = "Eggs kept for hatching must be greater than zero")
        private Integer eggsKeptForHatching;

        private String notes;
    }
}
