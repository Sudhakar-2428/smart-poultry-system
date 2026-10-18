package com.poultry.backend.security;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Validates Google OAuth2 configuration at application startup.
 * Detects missing, empty, or placeholder credentials and logs server-side warnings
 * without exposing sensitive client secrets.
 */
@Slf4j
@Component
public class GoogleOAuthConfigValidator {

    public static final String PLACEHOLDER_CLIENT_ID = "google-client-id-dev-placeholder";
    public static final String PLACEHOLDER_CLIENT_SECRET = "google-client-secret-dev-placeholder";

    @Getter
    @Value("${spring.security.oauth2.client.registration.google.client-id:}")
    private String clientId;

    @Value("${spring.security.oauth2.client.registration.google.client-secret:}")
    private String clientSecret;

    @PostConstruct
    public void validateConfiguration() {
        if (!isConfigured()) {
            log.warn("==========================================================================================");
            log.warn("SMARTPOULTRY GOOGLE OAUTH CONFIGURATION NOTICE:");
            log.warn("Google OAuth credentials (GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET) are missing or placeholder.");
            log.warn("Google authentication will fail gracefully locally with a helpful message instead of");
            log.warn("redirecting users to Google with an invalid client (preventing Error 401: invalid_client).");
            log.warn("To enable Google Login and Sign-Up, add valid Google Cloud Web Application credentials to .env:");
            log.warn("  GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com");
            log.warn("  GOOGLE_CLIENT_SECRET=your-client-secret");
            log.warn("  Authorized Redirect URI: http://localhost:8081/login/oauth2/code/google");
            log.warn("==========================================================================================");
        } else {
            String maskedId = clientId.length() > 14 
                    ? clientId.substring(0, 10) + "..." + clientId.substring(clientId.length() - 4) 
                    : "configured";
            log.info("Google OAuth is successfully configured with Web Client ID: {}", maskedId);
        }
    }

    /**
     * Returns true only when valid, non-placeholder Google OAuth credentials are present.
     */
    public boolean isConfigured() {
        if (clientId == null || clientId.isBlank() || clientId.equals(PLACEHOLDER_CLIENT_ID)
                || clientId.equals("${GOOGLE_CLIENT_ID}") || clientId.toLowerCase().contains("placeholder")) {
            return false;
        }
        if (clientSecret == null || clientSecret.isBlank() || clientSecret.equals(PLACEHOLDER_CLIENT_SECRET)
                || clientSecret.equals("${GOOGLE_CLIENT_SECRET}") || clientSecret.toLowerCase().contains("placeholder")) {
            return false;
        }
        return true;
    }
}
