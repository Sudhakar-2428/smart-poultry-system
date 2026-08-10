package com.poultry.backend.service.impl;

import com.poultry.backend.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EmailServiceImpl implements EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Override
    public void sendEscalationEmail(String toEmail, String subject, String body) {
        log.info("Sending Email Alert to: {} | Subject: {}", toEmail, subject);
        if (mailSender != null) {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setTo(toEmail);
                message.setSubject(subject);
                message.setText(body);
                mailSender.send(message);
                log.info("Email alert successfully sent via JavaMailSender to {}", toEmail);
            } catch (Exception e) {
                log.warn("Could not send email via SMTP (logged dispatch): {}", e.getMessage());
            }
        } else {
            log.info("JavaMailSender not configured. Email logged dispatch: [To: {}, Subject: '{}', Body: '{}']", toEmail, subject, body);
        }
    }
}
