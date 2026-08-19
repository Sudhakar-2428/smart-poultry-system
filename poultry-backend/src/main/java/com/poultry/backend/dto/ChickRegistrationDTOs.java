package com.poultry.backend.dto;

import com.poultry.backend.entity.Breed;
import com.poultry.backend.entity.ChickenCategory;
import com.poultry.backend.entity.ChickenStatus;
import com.poultry.backend.entity.Gender;
import com.poultry.backend.entity.HealthStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

public class ChickRegistrationDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegisteredChickDTO {
        private Long id;
        private String chickenCode;
        private Long motherId;
        private String motherCode;
        private String motherName;
        private Long fatherId;
        private String fatherCode;
        private String fatherName;
        private Breed breed;
        private ChickenCategory category;
        private Gender gender;
        private String origin;
        private LocalDate dateOfBirth;
        private HealthStatus healthStatus;
        private ChickenStatus status;
        private String hatchBatchCode;
        private String eggBatchCode;
        private String pairingCode;
        private String qrCodeUrl;
        private Integer ageInDays;
        private Boolean isEligibleForSeparation;
        private String chickStatus;
        private LocalDate separationDate;
        private String separatedBy;
        private String genderStatus;
        private LocalDate genderIdentifiedDate;
        private String genderIdentifiedBy;
        private Long currentFosterHenId;
        private String currentFosterHenCode;
        private String currentFosterHenName;
        private LocalDate transferDate;
        private String transferredBy;
        private String transferReason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TransferChickRequest {
        private List<Long> chickIds;
        private Long destinationHenId;
        private String reason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TransferChickResponse {
        private Long destinationHenId;
        private String destinationHenCode;
        private String destinationHenName;
        private Integer transferredCount;
        private Integer previousChicksWithHenCount;
        private Integer newChicksWithHenCount;
        private List<RegisteredChickDTO> transferredChicks;
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IdentifyChickGenderRequest {
        private Long chickId;
        private Gender gender; // MALE or FEMALE
        private Boolean identifyLater; // If true, sets genderStatus = PENDING
        private String reason; // Optional reason for gender correction
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IdentifyChickGenderResponse {
        private Long chickId;
        private String chickenCode;
        private Gender gender;
        private String genderStatus;
        private LocalDate genderIdentifiedDate;
        private String genderIdentifiedBy;
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChickWithHenSummaryDTO {
        private Long motherId;
        private String motherCode;
        private String motherName;
        private Integer totalChicksWithHen;
        private Integer readyForSeparationCount;
        private Integer averageAgeInDays;
        private List<RegisteredChickDTO> chicks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SeparateChicksRequest {
        private Long motherId;
        private List<Long> chickIds;
        private LocalDate separationDate;
        private String notes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SeparateChicksResponse {
        private Long motherId;
        private String motherCode;
        private Integer separatedCount;
        private Integer remainingChicksWithHenCount;
        private List<RegisteredChickDTO> separatedChicks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChickRegistrationSummaryResponse {
        private String hatchBatchCode;
        private Integer totalRegisteredChicks;
        private String motherHenCode;
        private String fatherRoosterCode;
        private Integer hatchBatchSequence;
        private List<RegisteredChickDTO> registeredChicks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ParentChickStatsResponse {
        private Long chickenId;
        private String chickenCode;
        private String name;
        private String gender;
        private Long totalHatchBatches;
        private Long totalChicksProduced;
        private Long currentHatchChicks;
        private Long partnerHensCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegisterChicksRequest {
        private Long motherId;
        private String motherCode;
        private Long incubatorBatchId;
        private Long eggBatchId;
        private Integer count;
        private LocalDate hatchDate;
        private String remarks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChickReportDTO {
        private String reportTitle;
        private String groupName;
        private Long totalChicks;
        private Double healthyPercentage;
        private List<RegisteredChickDTO> chicks;
    }
}
