package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

public class SmsDTOs {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SmsResponse {
        private String recipientNumber;
        private String recipientRole;
        private String message;
        private String status; // SMS_REQUESTED, SMS_PROVIDER_ACCEPTED, SMS_NOT_CONFIGURED, SMS_FAILED
        private String providerMessageId;
        private LocalDateTime timestamp;
        private String notes;
    }
}
