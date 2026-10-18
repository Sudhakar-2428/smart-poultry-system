package com.poultry.backend.controller;

import com.poultry.backend.security.CustomOAuth2AuthorizationRequestResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Fallback controller for OAuth authorization requests when the OAuth client
 * is not configured (e.g. placeholder client ID).
 * Instead of displaying an unhandled 404 or redirecting to Google with an invalid_client error,
 * this controller redirects the user back to SmartPoultry with a helpful notification.
 */
@Slf4j
@Controller
public class OAuthAuthorizationController {

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @GetMapping("/oauth2/authorization/{provider}")
    public void handleUnconfiguredOAuthRedirect(
            @PathVariable String provider,
            @RequestParam(required = false) String action,
            HttpServletRequest request,
            HttpServletResponse response) throws IOException {

        String sessionAction = (String) request.getSession().getAttribute(CustomOAuth2AuthorizationRequestResolver.SESSION_ATTR_ACTION);
        if (sessionAction == null) {
            sessionAction = action != null ? action : "LOGIN";
        }

        String targetPage = "SIGNUP".equalsIgnoreCase(sessionAction) ? "/signup.html" : "/login.html";
        String message = "Google sign-in is not configured yet. Please configure valid GOOGLE_CLIENT_ID credentials in .env or sign in with your email and password.";

        log.warn("OAuth authorization fallback invoked for provider '{}' (action={}). Redirecting to {}.",
                provider, sessionAction, targetPage);

        String redirectUrl = frontendUrl + targetPage + "?error=google_not_configured&message="
                + URLEncoder.encode(message, StandardCharsets.UTF_8);

        response.sendRedirect(redirectUrl);
    }
}
