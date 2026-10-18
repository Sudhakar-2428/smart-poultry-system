package com.poultry.backend.dto;

import com.poultry.backend.entity.ItemType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesOrderItemResponse {
    private Long id;
    private ItemType itemType;
    private Long chickenId;
    private String chickenCode;
    private String chickenName;
    private String breed;
    private String gender;
    private Double weight;
    private Long eggBatchId;
    private String eggBatchCode;
    private String eggSourceAllocation;
    private Double quantity;
    private Double unitPrice;
    private Double totalPrice;
    private String remarks;
}
