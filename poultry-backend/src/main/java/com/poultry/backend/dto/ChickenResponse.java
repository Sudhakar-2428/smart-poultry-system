package com.poultry.backend.dto;

import com.poultry.backend.entity.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChickenResponse {
    private Long id;
    private Long farmId;
    private String chickenCode;
    private String name;
    private Breed breed;
    private ChickenCategory category;
    private Gender gender;
    private LocalDate dateOfBirth;
    private Long ageInDays;
    private Long ageInMonths;
    private Double weight;
    private String color;
    private ChickenStatus status;
    private HealthStatus healthStatus;
    private ChickenOrigin origin;
    private LocalDate purchaseDate;
    private Double purchaseCost;
    private String supplierName;
    private String supplierContact;
    private String wingTagNumber;
    private String legBandNumber;
    private Boolean vaccinated;
    private List<ChickenVaccinationDTO> vaccinations;
    private Long motherId;
    private String motherCode;
    private Long fatherId;
    private String fatherCode;
    private Long pairId;
    private String chickStatus;
    private String genderStatus;
    private Long currentFosterHenId;
    private String currentFosterHenCode;
    private LocalDate separationDate;
    private LocalDateTime separationTime;
    private String separatedBy;
    private LocalDate transferDate;
    private LocalDateTime transferTime;
    private String transferReason;
    private String transferredBy;
    private Long eggBatchId;
    private Long hatchResultId;
    private LocalDate saleDate;
    private LocalDate deathDate;
    private SaleEligibility saleEligibility;
    private String saleEligibilityReason;
    private String photoUrl;
    private String remarks;
    private com.poultry.backend.entity.HenLifecycleStage lifecycleStage;
    private Integer vaccinationCount;
    private List<ChickenTimelineEventDTO> timeline;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
