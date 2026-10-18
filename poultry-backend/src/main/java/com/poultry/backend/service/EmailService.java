package com.poultry.backend.service;

public interface EmailService {
    void sendEscalationEmail(String toEmail, String subject, String body);

    void sendWorkerInvitationEmail(String toEmail, String workerName, String farmName, String invitedRole, String invitationToken, String invitedBy);

    void sendWorkerVerificationOtp(String toEmail, String workerName, String otpCode);

    void sendPasswordResetEmail(String toEmail, String resetToken);
}
