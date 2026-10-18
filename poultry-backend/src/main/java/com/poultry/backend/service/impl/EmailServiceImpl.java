package com.poultry.backend.service.impl;

import com.poultry.backend.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EmailServiceImpl implements EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Override
    public void sendEscalationEmail(String toEmail, String subject, String body) {
        log.info("Sending Email Alert to: {} | Subject: {}", toEmail, subject);
        dispatchEmail(toEmail, subject, body);
    }

    @Override
    public void sendWorkerInvitationEmail(String toEmail, String workerName, String farmName, String invitedRole, String invitationToken, String invitedBy) {
        String subject = "You're invited to join " + farmName + " on SmartPoultry";
        String registrationLink = frontendUrl + "/register-worker.html?token=" + invitationToken;

        String body = "Hello " + workerName + ",\n\n"
                + "You have been invited by " + invitedBy + " to join " + farmName + " on SmartPoultry.\n"
                + "Assigned Role: " + invitedRole + "\n\n"
                + "To complete your worker registration, please click the secure link below:\n"
                + registrationLink + "\n\n"
                + "You will be prompted to confirm your registered phone number, verify your email, and create your password.\n\n"
                + "Note: This invitation link is unique and secure. Do not share it with others.\n\n"
                + "Best regards,\n"
                + "SmartPoultry Management Team";

        log.info("Sending Worker Invitation Email to: {} | Farm: {} | Role: {}", toEmail, farmName, invitedRole);
        dispatchEmail(toEmail, subject, body);
    }

    @Override
    public void sendWorkerVerificationOtp(String toEmail, String workerName, String otpCode) {
        String subject = "Your SmartPoultry Email Verification Code";
        String body = "Hello " + (workerName != null ? workerName : "Worker") + ",\n\n"
                + "Your 6-digit email verification code for SmartPoultry worker registration is:\n\n"
                + "        " + otpCode + "\n\n"
                + "This code will expire in 15 minutes.\n"
                + "If you did not request this verification, please contact your farm administrator.\n\n"
                + "Best regards,\n"
                + "SmartPoultry Management Team";

        log.info("Sending Email Verification OTP to: {} | Code: {}", toEmail, otpCode);
        dispatchEmail(toEmail, subject, body);
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String resetToken) {
        String subject = "Reset your SmartPoultry password";
        String resetLink = frontendUrl + "/reset-password.html?token=" + resetToken;

        String body = "Hello,\n\n"
                + "We received a request to reset your SmartPoultry password.\n\n"
                + "To choose a new password, click the link below:\n"
                + resetLink + "\n\n"
                + "This password reset link will expire in 30 minutes and can only be used once.\n"
                + "If you did not request a password reset, you can safely ignore this email.\n\n"
                + "Best regards,\n"
                + "SmartPoultry Security Team";

        log.info("Sending Password Reset Email to: {}", toEmail);
        dispatchEmail(toEmail, subject, body);
    }

    private void dispatchEmail(String toEmail, String subject, String body) {
        if (mailSender != null) {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setTo(toEmail);
                message.setSubject(subject);
                message.setText(body);
                mailSender.send(message);
                log.info("Email successfully sent via JavaMailSender to {}", toEmail);
            } catch (Exception e) {
                log.warn("Could not send email via SMTP (logged dispatch): {}", e.getMessage());
            }
        } else {
            log.info("JavaMailSender not configured. Email logged dispatch: [To: {}, Subject: '{}', Body: '{}']", toEmail, subject, body);
        }
    }
}
