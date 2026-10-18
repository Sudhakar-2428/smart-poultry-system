package com.poultry.backend.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class OAuth2AuthenticationFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        log.warn("OAuth2 Google authentication failure: {}", exception.getMessage());

        String action = (String) request.getSession().getAttribute(CustomOAuth2AuthorizationRequestResolver.SESSION_ATTR_ACTION);
        String targetPage = "SIGNUP".equalsIgnoreCase(action) ? "/signup.html" : "/login.html";

        String errorCode = "google_auth_failed";
        String userMessage = "Google sign-in could not be completed. Please try again or use email and password.";

        if (exception.getMessage() != null && exception.getMessage().contains("not configured")) {
            errorCode = "google_not_configured";
            userMessage = "Google sign-in is not configured yet. Please configure valid Google credentials or sign in with your email and password.";
        }

        String targetUrl = frontendUrl + targetPage + "?error=" + URLEncoder.encode(errorCode, StandardCharsets.UTF_8)
                + "&message=" + URLEncoder.encode(userMessage, StandardCharsets.UTF_8);

        getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }
}
