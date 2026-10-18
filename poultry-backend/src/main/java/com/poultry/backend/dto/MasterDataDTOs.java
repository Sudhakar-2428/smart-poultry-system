package com.poultry.backend.dto;

import com.poultry.backend.entity.FarmRole;
import com.poultry.backend.entity.MasterDataCategory;
import com.poultry.backend.entity.MasterDataStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

public class MasterDataDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MasterDataResponse {
        private Long id;
        private Long farmId;
        private MasterDataCategory category;
        private String parentCategory;
        private String name;
        private String code;
        private String description;
        private String unit;
        private MasterDataStatus status;
        private Boolean isSystem;
        private Integer sortOrder;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private String createdBy;
        private String updatedBy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateMasterDataRequest {
        @NotNull(message = "Category is required")
        private MasterDataCategory category;

        private String parentCategory;

        @NotBlank(message = "Name is required")
        private String name;

        private String code;
        private String description;
        private String unit;
        private Integer sortOrder;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateMasterDataRequest {
        private String parentCategory;

        @NotBlank(message = "Name is required")
        private String name;

        private String code;
        private String description;
        private String unit;
        private Integer sortOrder;
        private MasterDataStatus status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerPermissionResponse {
        private Long workerId;
        private Long farmMemberId;
        private Long farmId;
        private String fullName;
        private String email;
        private FarmRole role;
        private Boolean canManageMasterData;
        private Boolean canManageLifecycleSettings;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateWorkerPermissionRequest {
        private Boolean canManageMasterData;
        private Boolean canManageLifecycleSettings;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConfigurationAuditLogResponse {
        private Long id;
        private Long farmId;
        private Long actorId;
        private String actorName;
        private String actorRole;
        private String permissionUsed;
        private String operationType;
        private String entityType;
        private String entityName;
        private String category;
        private String previousValue;
        private String newValue;
        private String details;
        private LocalDateTime createdAt;
    }
}
