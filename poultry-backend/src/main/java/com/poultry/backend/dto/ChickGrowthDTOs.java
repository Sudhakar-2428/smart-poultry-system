package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

public class ChickGrowthDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChickGrowthDashboardStats {
        private Long totalChicks;
        private Long chicksWithHen;
        private Long totalGrowing;
        private Long age0To30Days;
        private Long age30To60Days;
        private Long age60To90Days;
        private Long age90To120Days;
        private Long readyForGenderId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MotherHenGroupDTO {
        private Long henId;
        private String henCode;
        private String henName;
        private String breed;
        private Integer totalChicks;
        private Integer chicksWithHen;
        private Integer separatedChicks;
        private Integer transferredChicks;
        private Integer genderPending;
        private Integer genderIdentified;
        private List<GrowingChickDTO> chicks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GrowingChickDTO {
        private Long id;
        private String chickenCode;
        private String name;
        private Long motherId;
        private String motherCode;
        private String motherName;
        private Long fatherId;
        private String fatherCode;
        private String fatherName;
        private Long eggBatchId;
        private String hatchBatchCode;
        private LocalDate dateOfBirth;
        private Long ageInDays;
        private String breed;
        private String gender; // MALE, FEMALE, UNKNOWN
        private String genderStatus; // PENDING, IDENTIFIED
        private String chickStatus; // WITH_MOTHER, SEPARATED, WITH_FOSTER_HEN
        private Long currentFosterHenId;
        private String currentFosterHenCode;
        private String currentFosterHenName;
        private Boolean isSeparated;
        private LocalDate separationDate;
        private String separationTime;
        private String separatedBy;
        private LocalDate transferDate;
        private String transferTime;
        private String transferReason;
        private String transferredBy;
        private String healthStatus;
        private Double weight;
        private String status;
        private String remarks;
        private Boolean isReadyForSeparation; // age >= 35 && chickStatus == WITH_MOTHER
        private Boolean isReadyForGenderId; // genderStatus == PENDING && (chickStatus == SEPARATED || age >= 35)
        private Boolean hasMaturityIndication; // 70 <= age <= 90
        private String maturityIndicationText; // "Advanced Growing / Maturity Preparation"
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChickGrowthOverviewResponse {
        private ChickGrowthDashboardStats stats;
        private List<MotherHenGroupDTO> motherGroups;
        private List<GrowingChickDTO> allGrowingChicks;
    }
}
