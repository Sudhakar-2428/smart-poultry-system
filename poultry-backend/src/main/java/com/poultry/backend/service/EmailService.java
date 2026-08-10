package com.poultry.backend.service;

public interface EmailService {
    void sendEscalationEmail(String toEmail, String subject, String body);
}
