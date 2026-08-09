package com.poultry.backend.dto;

import com.poultry.backend.entity.Breed;
import com.poultry.backend.entity.ChickenCategory;
import com.poultry.backend.entity.ChickenStatus;
import com.poultry.backend.entity.HealthStatus;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateChickenRequest {

    @Size(max = 100, message = "Name cannot exceed 100 characters")
    private String name;

    private Breed breed;

    private ChickenCategory category;

    @Positive(message = "Weight must be greater than 0 kg")
    private Double weight;

    private HealthStatus healthStatus;

    private String healthSymptoms;

    private ChickenStatus status;

    private String remarks;
}
