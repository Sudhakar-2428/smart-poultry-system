package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EggInventoryResponse {
    private Integer availableEggs;
    private Integer damagedEggs;
    private Integer availableDamagedEggs;
    private Integer soldEggs;
    private Integer soldDamagedEggs;
    private Integer totalCollectedEggs;
}
