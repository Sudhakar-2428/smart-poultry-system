package com.poultry.backend.dto;

import com.poultry.backend.entity.ChickLifecycleNotificationStatus;
import com.poultry.backend.entity.ChickLifecycleNotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public class ChickLifecycleNotificationDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChickNotificationResponse {
        private Long id;
        private Long farmId;
        private ChickLifecycleNotificationType notificationType;
        private ChickLifecycleNotificationStatus status;
        private Long henId;
        private String henCode;
        private String henName;
        private Long chickId;
        private String chickCode;
        private Long hatchBatchId;
        private String title;
        private String message;
        private Integer readyChickCount;
        private List<String> chickCodes;
        private LocalDateTime createdAt;
        private LocalDateTime dismissedAt;
        private LocalDateTime resolvedAt;
    }
}
