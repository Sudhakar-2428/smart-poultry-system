package com.poultry.backend.service;

import com.poultry.backend.dto.*;

public interface AuthService {
    AuthResponse login(LoginRequest loginRequest);
    UserDto register(RegisterRequest registerRequest);

    UserDto registerOwner(OwnerRegisterRequest request);
    UserDto registerWorker(WorkerRegisterRequest request);
    void verifyEmail(EmailVerificationRequest request);
    void joinFarm(JoinFarmRequest request);

    // Password Recovery
    void forgotPassword(AuthSecurityDTOs.ForgotPasswordRequest request);
    void resetPassword(AuthSecurityDTOs.ResetPasswordRequest request);

    // Worker Pre-Registration & Self-Activation
    AuthSecurityDTOs.WorkerLookupResponse getWorkerInvitationByToken(String token);
    AuthSecurityDTOs.WorkerLookupResponse lookupWorkerInvitation(AuthSecurityDTOs.WorkerLookupRequest request);
    void verifyWorkerOtp(AuthSecurityDTOs.WorkerVerifyCodeRequest request);
    AuthResponse completeWorkerRegistration(AuthSecurityDTOs.WorkerCompleteRegistrationRequest request);

    // Google Primary Owner Authentication
    AuthResponse processGoogleAuth(AuthSecurityDTOs.GoogleAuthRequest request);
    AuthResponse processGoogleOidc(String googleSub, String email, String fullName, String targetAction, String farmName, String farmAddress);
    AuthResponse completeGoogleSignup(AuthSecurityDTOs.GoogleCompleteSignupRequest request);
}
