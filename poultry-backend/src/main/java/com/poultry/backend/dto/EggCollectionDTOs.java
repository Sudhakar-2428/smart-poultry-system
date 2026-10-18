package com.poultry.backend.dto;

import com.poultry.backend.entity.EggCollectionStatus;
import com.poultry.backend.entity.EggItemStatus;
import com.poultry.backend.entity.EggPurpose;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;
import java.util.List;

public class EggCollectionDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EggCollectionResponse {
        private Long id;
        private Long femaleChickenId;
        private String femaleChickenCode;
        private String femaleChickenName;
        private String femaleChickenBreed;
        private String femaleChickenPhotoUrl;
        
        private Long maleChickenId;
        private String maleChickenCode;
        private String maleChickenName;
        private String maleChickenBreed;
        
        private Long breedingPairId;
        private String pairCode;
        private LocalDate pairingDate;
        private Long daysSincePairing;
        private LocalDate eggLayingStartedDate;
        private Integer currentBatchNumber;
        private String batchCode; // e.g. EB-101-03
        
        private Integer todayEggCount;
        private Integer totalEggCount;
        private EggCollectionStatus status;
        private String remarks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyEggRecordRequest {
        @NotNull(message = "Egg collection record ID is required")
        private Long eggCollectionId;

        @NotNull(message = "Collection date is required")
        private LocalDate collectionDate;

        @NotNull(message = "Number of eggs is required")
        @Min(value = 1, message = "Number of eggs must be at least 1")
        private Integer numberOfEggs;

        @NotNull(message = "Broken eggs count is required")
        @Min(value = 0, message = "Broken eggs count cannot be negative")
        private Integer brokenEggs;

        @Min(value = 0)
        private Integer damagedEggs;

        @Min(value = 0)
        private Integer crackedEggs;

        @Min(value = 0)
        private Integer doubleYolkEggs;

        @Min(value = 0)
        private Integer healthyEggs;

        private EggPurpose purpose; // Initial purpose for healthy eggs (e.g. HATCHING, SALE, HOME_CONSUMPTION)

        private String remarks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EggItemResponse {
        private Long id;
        private String eggCode;
        private Long femaleChickenId;
        private String femaleChickenCode;
        private String femaleChickenName;
        private Long maleChickenId;
        private String maleChickenCode;
        private String maleChickenName;
        private Integer batchNumber;
        private String batchCode; // e.g. EB-101-03
        private LocalDate collectionDate;
        private EggItemStatus status;
        private EggPurpose purpose;
        private String eggQuality;
        private Boolean isMovedToHatching;
        private String remarks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateEggPurposeRequest {
        @NotNull(message = "Egg ID is required")
        private Long eggId;

        @NotNull(message = "Purpose is required")
        private EggPurpose purpose;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SendToHatchingRequest {
        @NotNull(message = "List of egg IDs is required")
        private List<Long> eggIds;

        private String targetBatchCode;
        private String remarks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DashboardStatsResponse {
        private Long totalActiveLayingHens;
        private Long todayEggs;
        private Long weeklyEggs;
        private Long monthlyEggs;
        private Long eggsForHatching;
        private Long eggsForSale;
        private Long eggsForHomeUse;
        private Long brokenEggs;
        private Double averageEggsPerHen;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BatchSummaryResponse {
        private String batchCode;
        private Long sourceHenId;
        private String sourceHenCode;
        private String sourceHenName;
        private Integer batchNumber;
        private LocalDate startDate;
        private LocalDate endDate;
        private Integer totalEggs;
        private Integer healthyEggs;
        private Integer brokenEggs;
        private Integer damagedEggs;
        private Integer crackedEggs;
        private Integer doubleYolkEggs;
        private Integer selectedForHatching;
        private Integer selectedForSale;
        private Integer selectedForHomeUse;
        private String batchStatus;
        private EggPurpose purpose;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HenLayingProfileResponse {
        private Long henId;
        private String henCode;
        private String henName;
        private String henBreed;
        private String age;
        private Double weight;
        private String healthStatus;
        
        private Long roosterId;
        private String roosterCode;
        private String roosterName;
        
        private LocalDate pairingDate;
        private LocalDate eggLayingStartedDate;
        private LocalDate lastEggCollectionDate;
        private Integer currentBatchNumber;
        private Integer totalEggs;
        private Integer healthyEggs;
        private Integer brokenEggs;
        
        private List<BatchSummaryResponse> batchHistory;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoosterHenSummary {
        private Long henId;
        private String henCode;
        private String henName;
        private String henBreed;
        private Integer currentBatch;
        private Integer totalEggsCollected;
        private Integer eggsSelectedForHatching;
        private Integer hatchedChicks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoosterLayingProfileResponse {
        private Long roosterId;
        private String roosterCode;
        private String roosterName;
        private String roosterBreed;
        private Integer totalPartnerHens;
        private Integer totalEggsCollected;
        private Integer totalEggsSelectedForHatching;
        private Integer totalHatchedChicks;
        private List<RoosterHenSummary> henSummaries;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EligibleHenResponse {
        private Long henId;
        private String henCode;
        private String henName;
        private String breed;
        private String category;
        private String gender;
        private String status;
        private String photoUrl;

        private Long pairingId;
        private String pairCode;
        private LocalDate pairingDate;
        private Long daysSincePairing;

        private Long roosterId;
        private String roosterCode;
        private String roosterName;
        private String roosterBreed;
        private String roosterPhotoUrl;

        private Boolean eggLayingActive;
        private LocalDate eggLayingStartedDate;
        private Integer currentBatchNumber;
        private String batchCode;

        private String todayQueueStatus;
        private Integer todayEggCount;
        private Integer totalEggCount;
        private String todayCollectionStatus;
        private Long collectionId;
        private Long queueItemId;
        private String assignedWorkerEmail;

        private String lifecycleState; // ACTIVE_EGG_COLLECTION, HATCHING_STARTED, REMOVED_FROM_ACTIVE_EGG_COLLECTION
        private Boolean naturalHatchingRecommended;
        private Boolean naturalHatchingEligible;
        private Integer undamagedEggCount;
        private Integer damagedEggCount;
        private LocalDate hatchingStartedDate;
        private Integer hatchingEggsKept;
        private String hatchingBatchCode;
        private Long daysSinceHatchingStart;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StopEggLayingRequest {
        private String reason;
    }
}
