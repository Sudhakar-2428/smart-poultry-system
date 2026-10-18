package com.poultry.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

/**
 * Custom OAuth2AuthorizationRequestResolver that:
 * 1. Tracks user intent (LOGIN vs SIGNUP) based on query parameters or Referer.
 * 2. Pre-validates Google OAuth configuration.
 *    If GOOGLE_CLIENT_ID is missing or placeholder, returns null so Spring Security
 *    does NOT redirect to Google (preventing Error 401: invalid_client).
 *    The request then falls through to the unconfigured OAuth handler which redirects
 *    to the frontend with a clear, user-friendly notification.
 */
@Slf4j
@Component
public class CustomOAuth2AuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {

    public static final String SESSION_ATTR_ACTION = "google_oauth_action";

    private final OAuth2AuthorizationRequestResolver defaultResolver;
    private final GoogleOAuthConfigValidator configValidator;

    public CustomOAuth2AuthorizationRequestResolver(
            ClientRegistrationRepository clientRegistrationRepository,
            GoogleOAuthConfigValidator configValidator) {
        this.defaultResolver = new DefaultOAuth2AuthorizationRequestResolver(
                clientRegistrationRepository, "/oauth2/authorization");
        this.configValidator = configValidator;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        OAuth2AuthorizationRequest authRequest = defaultResolver.resolve(request);
        return process(request, authRequest);
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
        OAuth2AuthorizationRequest authRequest = defaultResolver.resolve(request, clientRegistrationId);
        return process(request, authRequest);
    }

    private OAuth2AuthorizationRequest process(HttpServletRequest request, OAuth2AuthorizationRequest authRequest) {
        if (authRequest == null) {
            return null;
        }

        // Determine intended action: LOGIN vs SIGNUP
        String action = request.getParameter("action");
        if (action == null || action.isBlank()) {
            String referer = request.getHeader("Referer");
            if (referer != null && referer.contains("signup.html")) {
                action = "SIGNUP";
            } else {
                action = "LOGIN";
            }
        }
        request.getSession().setAttribute(SESSION_ATTR_ACTION, action.toUpperCase());

        // Validate Google client ID configuration
        if (!configValidator.isConfigured()) {
            log.warn("OAuth2 request for Google intercepted: GOOGLE_CLIENT_ID is not configured. Aborting redirection to Google to prevent invalid_client error.");
            return null; // Return null so Spring Security does NOT send an invalid client ID to Google
        }

        return authRequest;
    }
}
