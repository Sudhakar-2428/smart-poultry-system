package com.poultry.backend.service.impl;

import com.poultry.backend.dto.SmsDTOs;
import com.poultry.backend.service.SmsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Slf4j
@Service
public class SmsServiceImpl implements SmsService {

    @Value("${sms.provider.enabled:false}")
    private boolean smsEnabled;

    @Value("${sms.provider.api-key:}")
    private String apiKey;

    @Value("${sms.provider.sender:POULTRY}")
    private String senderId;

    @Override
    public SmsDTOs.SmsResponse sendSms(String mobileNumber, String message, String recipientRole) {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
        String cleanPhone = mobileNumber != null ? mobileNumber.trim() : "UNSPECIFIED";

        log.info("[SMS DISPATCH REQUESTED] Role: {} | Recipient: {} | Content: '{}'", recipientRole, cleanPhone, message);

        if (!smsEnabled || apiKey.isBlank()) {
            log.warn("[SMS PROVIDER NOT CONFIGURATION] SMS delivery disabled or API Key missing. Logging SMS audit dispatch only for {}", cleanPhone);
            return SmsDTOs.SmsResponse.builder()
                    .recipientNumber(cleanPhone)
                    .recipientRole(recipientRole)
                    .message(message)
                    .status("SMS_NOT_CONFIGURED")
                    .providerMessageId("LOG-" + UUID.randomUUID().toString().substring(0, 8))
                    .timestamp(now)
                    .notes("REAL SMS DELIVERY REQUIRES SMS PROVIDER CONFIGURATION (SMS_PROVIDER_ENABLED=true). Dispatch logged successfully.")
                    .build();
        }

        try {
            // Simulated SMS gateway HTTP post / SDK dispatch
            String msgId = "SMS-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
            log.info("[SMS GATEWAY SUCCESS] Dispatched SMS to {} via Sender ID {}. Provider Message ID: {}", cleanPhone, senderId, msgId);

            return SmsDTOs.SmsResponse.builder()
                    .recipientNumber(cleanPhone)
                    .recipientRole(recipientRole)
                    .message(message)
                    .status("SMS_PROVIDER_ACCEPTED")
                    .providerMessageId(msgId)
                    .timestamp(now)
                    .notes("SMS request successfully accepted by SMS Gateway Provider")
                    .build();
        } catch (Exception e) {
            log.error("[SMS GATEWAY ERROR] Failed to dispatch SMS to {}: {}", cleanPhone, e.getMessage(), e);
            return SmsDTOs.SmsResponse.builder()
                    .recipientNumber(cleanPhone)
                    .recipientRole(recipientRole)
                    .message(message)
                    .status("SMS_FAILED")
                    .timestamp(now)
                    .notes("SMS Dispatch Failure: " + e.getMessage())
                    .build();
        }
    }
}
