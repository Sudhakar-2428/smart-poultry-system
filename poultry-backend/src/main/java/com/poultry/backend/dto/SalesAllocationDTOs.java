package com.poultry.backend.dto;

import com.poultry.backend.entity.ItemType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

public class SalesAllocationDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AllocationRequest {
        private String productType; // CHICKEN, ROOSTER, CHICK, EGG
        private Integer quantity;
        private Double targetWeight; // Optional
        private Double weightTolerance; // Optional
        
        // Additional filters
        private String breed;
        private Integer minAgeDays;
        private Integer maxAgeDays;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AllocationResult {
        private String productType;
        private Integer requestedQuantity;
        private Integer matchedQuantity;
        private Integer approvalRequiredQuantity;
        private boolean isFullyAllocated;
        
        private List<AllocatedItem> items;
        private List<AllocatedItem> protectedItems;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AllocatedItem {
        private Long referenceId; // chickenId or eggBatchId
        private ItemType itemType; // CHICKEN or EGG_BATCH
        private Integer quantity; // For chickens/chicks it's 1. For eggs it's > 0
        private Double weight;
        private String code; // chickenCode or batchCode
    }
}
