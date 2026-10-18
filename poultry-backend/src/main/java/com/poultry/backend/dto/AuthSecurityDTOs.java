package com.poultry.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class AuthSecurityDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ForgotPasswordRequest {
        @NotBlank(message = "Email is required")
        @Email(message = "Valid email is required")
        private String email;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResetPasswordRequest {
        @NotBlank(message = "Reset token is required")
        private String token;

        @NotBlank(message = "New password is required")
        @Size(min = 6, message = "Password must be at least 6 characters")
        private String newPassword;

        @NotBlank(message = "Password confirmation is required")
        private String confirmPassword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerLookupRequest {
        private String token;
        private String email;
        @Pattern(regexp = "^$|^[0-9]{10}$", message = "Enter a valid 10-digit Indian mobile number.")
        private String phoneNumber;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerLookupResponse {
        private boolean matched;
        private String workerName;
        private String email;
        private String phoneNumberMatched;
        private String farmName;
        private String invitedRole;
        private String token;
        private boolean codeSent;
        private String message;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerVerifyCodeRequest {
        private String token;
        private String email;

        @NotBlank(message = "Verification code is required")
        private String code;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerCompleteRegistrationRequest {
        private String token;
        private String email;
        @Pattern(regexp = "^$|^[0-9]{10}$", message = "Enter a valid 10-digit Indian mobile number.")
        private String phoneNumber;
        private String code;

        @NotBlank(message = "Password is required")
        @Size(min = 6, message = "Password must be at least 6 characters")
        private String password;

        @NotBlank(message = "Confirm password is required")
        private String confirmPassword;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GoogleAuthRequest {
        @NotBlank(message = "Google ID token or authorization code is required")
        private String idToken;

        private String email;
        private String targetAction; // "LOGIN" or "REGISTER_FARM"
        private String farmName;
        private String farmAddress;

        public GoogleAuthRequest(String idToken, String targetAction, String farmName, String farmAddress) {
            this.idToken = idToken;
            this.targetAction = targetAction;
            this.farmName = farmName;
            this.farmAddress = farmAddress;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GoogleCompleteSignupRequest {
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        private String email;

        @NotBlank(message = "Google subject ID is required")
        private String googleSub;

        @NotBlank(message = "Full name is required")
        private String fullName;

        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = "^[0-9]{10}$", message = "Enter a valid 10-digit Indian mobile number.")
        private String phoneNumber;

        @NotBlank(message = "Farm name is required")
        private String farmName;

        private String farmAddress;

        private String signupToken;
    }
}
