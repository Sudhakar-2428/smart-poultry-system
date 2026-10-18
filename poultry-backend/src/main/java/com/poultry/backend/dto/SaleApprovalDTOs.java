package com.poultry.backend.dto;

import com.poultry.backend.dto.SalesAllocationDTOs.AllocatedItem;
import com.poultry.backend.entity.SaleApprovalDepartment;
import com.poultry.backend.entity.SaleApprovalStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public class SaleApprovalDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SaleApprovalCreateRequest {
        private Long farmId;
        private Long customerId;
        private String customerName;

        @NotBlank(message = "Product type is required")
        private String productType; // CHICKEN, ROOSTER, CHICK, EGG

        @NotNull(message = "Requested quantity is required")
        @Min(value = 1, message = "Requested quantity must be at least 1")
        private Integer requestedQuantity;

        @NotNull(message = "Eligible quantity is required")
        @Min(value = 0, message = "Eligible quantity cannot be negative")
        private Integer eligibleQuantity;

        @NotNull(message = "Protected quantity is required")
        @Min(value = 1, message = "Protected quantity must be at least 1")
        private Integer protectedQuantity;

        private String reason;
        private Long itemId;
        private String itemCode;
        private Long motherHenId;
        private String motherHenCode;
        private String requesterRole;
        private List<AllocatedItem> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SaleApprovalDecisionRequest {
        private String decisionReason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SaleApprovalResponse {
        private Long id;
        private String requestCode;
        private Long farmId;
        private String farmName;
        private Long customerId;
        private String customerName;
        private String productType;
        private SaleApprovalDepartment department;
        private String departmentLabel;
        private Integer requestedQuantity;
        private Integer eligibleQuantity;
        private Integer protectedQuantity;
        private String reason;
        private Long itemId;
        private String itemCode;
        private Long motherHenId;
        private String motherHenCode;
        private String requesterRole;
        private String sourceDetails;
        private String itemsJson;
        private SaleApprovalStatus status;
        private String requestedBy;
        private String requestedByEmail;
        private LocalDateTime requestedAt;
        private String decidedBy;
        private LocalDateTime decidedAt;
        private String decisionReason;
        private Long salesOrderId;
        private boolean canApprove;
        private LocalDateTime createdAt;
    }
}
