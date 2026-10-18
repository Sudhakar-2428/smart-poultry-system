package com.poultry.backend.security;

import com.poultry.backend.entity.FarmMember;
import com.poultry.backend.entity.FarmRole;
import com.poultry.backend.entity.MembershipStatus;
import com.poultry.backend.entity.Role;
import com.poultry.backend.entity.User;
import com.poultry.backend.entity.WorkerInvitation;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.repository.WorkerInvitationRepository;
import com.poultry.backend.util.JwtUtils;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Handles successful Google OAuth2 / OpenID Connect authentication.
 * 
 * Rules:
 * 1. Validates Google sub and email.
 * 2. Enforces verified email from Google.
 * 3. Enforces PRIMARY_OWNER role constraint (Workers, Managers, and non-owner roles rejected).
 * 4. Distinguishes LOGIN vs SIGNUP intents cleanly.
 * 5. For existing Primary Owners: issues JWT and logs in.
 * 6. For new Primary Owners: redirects to signup.html with signed token to complete farm details.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final WorkerInvitationRepository workerInvitationRepository;
    private final JwtUtils jwtUtils;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        try {
            OAuth2User oauth2User = (OAuth2User) authentication.getPrincipal();
            String sub = oauth2User.getAttribute("sub");
            String email = oauth2User.getAttribute("email");
            String name = oauth2User.getAttribute("name");
            Object emailVerifiedObj = oauth2User.getAttribute("email_verified");
            Boolean emailVerified = emailVerifiedObj instanceof Boolean ? (Boolean) emailVerifiedObj : true;

            // 1. Validate identity attributes
            if (sub == null || email == null || email.isBlank()) {
                log.warn("OAuth2 Google user missing sub or email attribute");
                String errorUrl = frontendUrl + "/login.html?error=google_missing_info&message="
                        + URLEncoder.encode("Google identity was missing email or ID.", StandardCharsets.UTF_8);
                getRedirectStrategy().sendRedirect(request, response, errorUrl);
                return;
            }

            // 2. Validate email is verified by Google
            if (Boolean.FALSE.equals(emailVerified)) {
                log.warn("OAuth2 Google email {} is unverified", email);
                String errorUrl = frontendUrl + "/login.html?error=unverified_email&message="
                        + URLEncoder.encode("Google email is not verified. Please verify your Google account before continuing.", StandardCharsets.UTF_8);
                getRedirectStrategy().sendRedirect(request, response, errorUrl);
                return;
            }

            final String normEmail = email.trim().toLowerCase();

            // 3. Determine intended action (LOGIN vs SIGNUP)
            String action = (String) request.getSession().getAttribute(CustomOAuth2AuthorizationRequestResolver.SESSION_ATTR_ACTION);
            if (action == null || action.isBlank()) {
                action = "LOGIN";
            }
            request.getSession().removeAttribute(CustomOAuth2AuthorizationRequestResolver.SESSION_ATTR_ACTION);

            log.info("Google OAuth2 callback: email={}, sub={}, action={}", normEmail, sub, action);

            // 4. Check existing account
            Optional<User> userOpt = userRepository.findByEmail(normEmail);

            if (userOpt.isPresent()) {
                User user = userOpt.get();

                // Check Google sub match if already linked
                if (user.getGoogleId() != null && !user.getGoogleId().equals(sub)) {
                    log.warn("Google OAuth rejected: googleId mismatch for user: {}", normEmail);
                    String errorUrl = frontendUrl + "/login.html?error=google_mismatch&message="
                            + URLEncoder.encode("Your Google account does not match the linked identity for this email.", StandardCharsets.UTF_8);
                    getRedirectStrategy().sendRedirect(request, response, errorUrl);
                    return;
                }

                // CRITICAL ARCHITECTURE RULE: Google authentication is ONLY for PRIMARY_OWNER
                List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
                boolean isPrimaryOwner = memberships.stream()
                        .anyMatch(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED);

                if (!isPrimaryOwner) {
                    log.warn("Google OAuth rejected: User {} is a worker or has non-owner role", normEmail);
                    String errorUrl = frontendUrl + "/login.html?error=google_role_restricted&message="
                            + URLEncoder.encode("Google sign-in is available only for Primary Owner accounts. Please use your registered email and password.", StandardCharsets.UTF_8);
                    getRedirectStrategy().sendRedirect(request, response, errorUrl);
                    return;
                }

                // If intent was SIGNUP, inform user that account already exists
                if ("SIGNUP".equalsIgnoreCase(action)) {
                    log.info("Google OAuth signup for existing Primary Owner: redirecting with account_exists message");
                    String redirectUrl = frontendUrl + "/login.html?error=account_exists&message="
                            + URLEncoder.encode("An account already exists for this Google account. Please use Google Login.", StandardCharsets.UTF_8);
                    getRedirectStrategy().sendRedirect(request, response, redirectUrl);
                    return;
                }

                // Link Google identity if not linked yet
                user.setGoogleId(sub);
                user.setAuthProvider("GOOGLE");
                user.setEmailVerified(true);
                user.setLastLogin(LocalDateTime.now());
                userRepository.save(user);

                // Generate authoritative SmartPoultry JWT
                CustomUserDetails userDetails = new CustomUserDetails(user, "PRIMARY_OWNER");
                String token = jwtUtils.generateToken(userDetails);

                log.info("Google OAuth2 successfully authenticated existing Primary Owner: {}", normEmail);
                String targetUrl = frontendUrl + "/login.html?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8)
                        + "&role=PRIMARY_OWNER&success=google_login";
                getRedirectStrategy().sendRedirect(request, response, targetUrl);

            } else {
                // User does not exist. Check if email belongs to a pending worker invitation!
                List<WorkerInvitation> workerInvitations = workerInvitationRepository.findAllPendingByEmail(normEmail);
                if (!workerInvitations.isEmpty()) {
                    log.warn("Google OAuth rejected: Google email {} belongs to a pending worker invitation", normEmail);
                    String errorUrl = frontendUrl + "/login.html?error=google_role_restricted&message="
                            + URLEncoder.encode("Google sign-in is available only for Primary Owner accounts. Please use your registered email and password.", StandardCharsets.UTF_8);
                    getRedirectStrategy().sendRedirect(request, response, errorUrl);
                    return;
                }

                // If intent was LOGIN, but no account exists:
                if ("LOGIN".equalsIgnoreCase(action)) {
                    log.info("Google OAuth login rejected: No account found for email: {}", normEmail);
                    String errorUrl = frontendUrl + "/login.html?error=no_account&message="
                            + URLEncoder.encode("No SmartPoultry account exists for this Google account. Please use Sign Up with Google to create your Primary Owner account.", StandardCharsets.UTF_8);
                    getRedirectStrategy().sendRedirect(request, response, errorUrl);
                    return;
                }

                // If intent was SIGNUP: redirect to complete farm profile with signed state token
                String signupToken = jwtUtils.generateGoogleSignupToken(normEmail, sub, name);
                log.info("Google OAuth signup: Redirecting new owner to complete farm details for email: {}", normEmail);

                String targetUrl = frontendUrl + "/signup.html?google_signup=true"
                        + "&email=" + URLEncoder.encode(normEmail, StandardCharsets.UTF_8)
                        + "&name=" + URLEncoder.encode(name != null ? name : "Farm Owner", StandardCharsets.UTF_8)
                        + "&sub=" + URLEncoder.encode(sub, StandardCharsets.UTF_8)
                        + "&token=" + URLEncoder.encode(signupToken, StandardCharsets.UTF_8);

                getRedirectStrategy().sendRedirect(request, response, targetUrl);
            }

        } catch (Exception ex) {
            log.error("Google OAuth2 authentication error: {}", ex.getMessage(), ex);
            String message = ex.getMessage() != null ? ex.getMessage() : "Google sign-in could not be completed. Please try again.";
            String targetUrl = frontendUrl + "/login.html?error=google_auth_failed&message=" + URLEncoder.encode(message, StandardCharsets.UTF_8);
            getRedirectStrategy().sendRedirect(request, response, targetUrl);
        }
    }
}
