package com.poultry.backend.service.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

public interface AiIntentExtractor {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class ExtractedIntent {
        private String intent;          // e.g. GET_EGG_PRODUCTION, GET_CHICKEN_FULL_PROFILE
        private String queryClassification; // SIMPLE_FACT, ANALYTICAL_QUERY, ENTITY_DETAIL, MODULE_DETAIL, WRITE_ACTION, NAVIGATION_REQUEST
        private String language;        // EN, TAMIL, TANGLISH, HINDI, HINGLISH, MIXED
        private String chickenCode;     // e.g. CHK-000006
        private String dateRange;       // TODAY, YESTERDAY, THIS_WEEK, THIS_MONTH, LIFETIME
        private String healthStatus;    // SICK, CRITICAL, HEALTHY
        private String targetModule;    // /flock.html, /egg-tracking.html, /health-records.html
        private Map<String, Object> parameters;
        private Double confidence;
        private Boolean requiresActionConfirmation;
        private String actionType;      // RECORD_EGG, UPDATE_HEALTH, DELETE_RECORD
    }

    ExtractedIntent extractIntent(String userPrompt, String conversationId);
}
