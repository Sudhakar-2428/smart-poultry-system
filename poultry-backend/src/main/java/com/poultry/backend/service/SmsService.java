package com.poultry.backend.service;

import com.poultry.backend.dto.SmsDTOs;

public interface SmsService {
    SmsDTOs.SmsResponse sendSms(String mobileNumber, String message, String recipientRole);
}
