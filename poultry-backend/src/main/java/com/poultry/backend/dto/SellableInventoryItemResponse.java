package com.poultry.backend.dto;

import com.poultry.backend.entity.SaleEligibility;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SellableInventoryItemResponse {
    private Long id;
    private String category; // "CHICKEN", "ROOSTER", "CHICK", "EGG"
    private String code;     // "CHK-000002", "EB-00001", etc.
    private String breed;
    private String gender;
    private String age;
    private String weight;
    private Double rawWeight;
    private Integer quantity;
    private String source;
    private Long motherId;
    private String hatchDate;
    private String healthStatus;
    private SaleEligibility eligibility;
    private String eligibilityReason;
    private String lifecycleStage;
    private String name;
    private String status;
    private Long farmId;
    private String farmName;
}
