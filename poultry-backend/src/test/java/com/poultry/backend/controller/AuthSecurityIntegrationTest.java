package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.AuthSecurityDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.repository.WorkerInvitationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class AuthSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private WorkerInvitationRepository workerInvitationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Farm testFarm;
    private User ownerUser;
    private User workerUser;
    private FarmMember ownerMember;
    private FarmMember workerMember;

    @BeforeEach
    void setUp() {
        testFarm = Farm.builder()
                .name("Sunrise Security Farm")
                .farmUniqueId("FARM-SEC-" + UUID.randomUUID().toString().substring(0, 8))
                .joinCode("JOINSEC1")
                .build();
        testFarm = farmRepository.save(testFarm);

        ownerUser = User.builder()
                .fullName("Primary Owner John")
                .email("owner.john." + UUID.randomUUID().toString().substring(0, 6) + "@farm.com")
                .phoneNumber("955500" + String.format("%04d", new java.util.Random().nextInt(10000)))
                .password(passwordEncoder.encode("OwnerSecurePass123"))
                .role(Role.USER)
                .isActive(true)
                .emailVerified(true)
                .build();
        ownerUser = userRepository.save(ownerUser);

        ownerMember = FarmMember.builder()
                .farm(testFarm)
                .user(ownerUser)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(ownerMember);

        workerUser = User.builder()
                .fullName("Field Worker Bob")
                .email("worker.bob." + UUID.randomUUID().toString().substring(0, 6) + "@farm.com")
                .phoneNumber("955501" + String.format("%04d", new java.util.Random().nextInt(10000)))
                .password(passwordEncoder.encode("WorkerPass123"))
                .role(Role.USER)
                .isActive(true)
                .emailVerified(true)
                .build();
        workerUser = userRepository.save(workerUser);

        workerMember = FarmMember.builder()
                .farm(testFarm)
                .user(workerUser)
                .role(FarmRole.WORKER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(workerMember);
    }

    // ==========================================
    // 1. FORGOT PASSWORD & RESET PASSWORD TESTS
    // ==========================================

    @Test
    @DisplayName("Forgot password with existing user generates secure token and responds successfully")
    void testForgotPassword_ExistingUser_Success() throws Exception {
        AuthSecurityDTOs.ForgotPasswordRequest request = new AuthSecurityDTOs.ForgotPasswordRequest(ownerUser.getEmail());

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        User updated = userRepository.findByEmail(ownerUser.getEmail()).orElseThrow();
        assertNotNull(updated.getPasswordResetToken(), "Password reset token must be generated");
        assertNotNull(updated.getPasswordResetExpiresAt(), "Password reset expiration must be set");
        assertTrue(updated.getPasswordResetExpiresAt().isAfter(LocalDateTime.now()), "Expiration must be in future");
    }

    @Test
    @DisplayName("Forgot password with non-existent user returns generic timing-safe success message")
    void testForgotPassword_NonExistentUser_SilentSuccess() throws Exception {
        AuthSecurityDTOs.ForgotPasswordRequest request = new AuthSecurityDTOs.ForgotPasswordRequest("nonexistent@domain.com");

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("Reset password with valid token updates password and clears token")
    void testResetPassword_Success() throws Exception {
        String token = UUID.randomUUID().toString().replace("-", "");
        ownerUser.setPasswordResetToken(token);
        ownerUser.setPasswordResetExpiresAt(LocalDateTime.now().plusMinutes(20));
        userRepository.save(ownerUser);

        AuthSecurityDTOs.ResetPasswordRequest request = new AuthSecurityDTOs.ResetPasswordRequest(
                token,
                "NewBrandSecurePass123",
                "NewBrandSecurePass123"
        );

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        User updated = userRepository.findByEmail(ownerUser.getEmail()).orElseThrow();
        assertNull(updated.getPasswordResetToken(), "Token must be invalidated after reset");
        assertNull(updated.getPasswordResetExpiresAt(), "Expiration must be cleared");
        assertTrue(passwordEncoder.matches("NewBrandSecurePass123", updated.getPassword()), "New password must match");
    }

    @Test
    @DisplayName("Reset password with expired token is rejected")
    void testResetPassword_ExpiredToken_Rejected() throws Exception {
        String token = UUID.randomUUID().toString().replace("-", "");
        ownerUser.setPasswordResetToken(token);
        ownerUser.setPasswordResetExpiresAt(LocalDateTime.now().minusMinutes(5));
        userRepository.save(ownerUser);

        AuthSecurityDTOs.ResetPasswordRequest request = new AuthSecurityDTOs.ResetPasswordRequest(
                token,
                "NewPass123",
                "NewPass123"
        );

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("expired")));
    }

    @Test
    @DisplayName("Reset password with mismatched passwords is rejected")
    void testResetPassword_MismatchedPasswords_Rejected() throws Exception {
        AuthSecurityDTOs.ResetPasswordRequest request = new AuthSecurityDTOs.ResetPasswordRequest(
                "dummyToken",
                "PasswordA123",
                "PasswordB123"
        );

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("do not match")));
    }

    // ==========================================
    // 2. WORKER REGISTRATION & VERIFICATION TESTS
    // ==========================================

    @Test
    @DisplayName("Worker lookup with valid invitation dispatches OTP and matches phone")
    void testWorkerLookup_Success() throws Exception {
        String inviteToken = UUID.randomUUID().toString();
        WorkerInvitation invitation = WorkerInvitation.builder()
                .farm(testFarm)
                .email("newworker@farm.com")
                .phoneNumber("9555444322")
                .workerName("Sam Operational Worker")
                .invitedRole(FarmRole.FARM_OPERATIONS_MANAGER)
                .invitedBy(ownerUser.getEmail())
                .invitationToken(inviteToken)
                .status("PENDING")
                .expiresAt(LocalDateTime.now().plusDays(7))
                .build();
        workerInvitationRepository.save(invitation);

        AuthSecurityDTOs.WorkerLookupRequest request = new AuthSecurityDTOs.WorkerLookupRequest(
                null,
                "newworker@farm.com",
                "9555444322"
        );

        mockMvc.perform(post("/api/v1/auth/worker/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(true))
                .andExpect(jsonPath("$.data.phoneNumberMatched").value("Phone number matched"))
                .andExpect(jsonPath("$.data.workerName").value("Sam Operational Worker"))
                .andExpect(jsonPath("$.data.invitedRole").value("FARM OPERATIONS MANAGER"));

        WorkerInvitation updated = workerInvitationRepository.findByInvitationToken(inviteToken).orElseThrow();
        assertNotNull(updated.getVerificationCode(), "OTP code must be generated");
    }

    @Test
    @DisplayName("Worker lookup with uninvited email is rejected with safe generic message")
    void testWorkerLookup_UninvitedEmail_Rejected() throws Exception {
        AuthSecurityDTOs.WorkerLookupRequest request = new AuthSecurityDTOs.WorkerLookupRequest(
                null,
                "stranger@domain.com",
                "9999888776"
        );

        mockMvc.perform(post("/api/v1/auth/worker/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("could not be verified")));
    }

    @Test
    @DisplayName("Worker completes registration and receives invited role FARM_OPERATIONS_MANAGER")
    void testWorkerCompleteRegistration_Success() throws Exception {
        String inviteToken = UUID.randomUUID().toString();
        WorkerInvitation invitation = WorkerInvitation.builder()
                .farm(testFarm)
                .email("ops.manager@farm.com")
                .phoneNumber("9555777889")
                .workerName("Alice Operations")
                .invitedRole(FarmRole.FARM_OPERATIONS_MANAGER)
                .invitedBy(ownerUser.getEmail())
                .invitationToken(inviteToken)
                .verificationCode("123456")
                .verificationCodeExpiresAt(LocalDateTime.now().plusMinutes(15))
                .isEmailVerified(true) // already verified OTP
                .status("PENDING")
                .expiresAt(LocalDateTime.now().plusDays(7))
                .build();
        workerInvitationRepository.save(invitation);

        AuthSecurityDTOs.WorkerCompleteRegistrationRequest request = new AuthSecurityDTOs.WorkerCompleteRegistrationRequest(
                inviteToken,
                "ops.manager@farm.com",
                "9555777889",
                "123456",
                "WorkerPassword123",
                "WorkerPassword123"
        );

        mockMvc.perform(post("/api/v1/auth/worker/complete-registration")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentFarmRole").value("FARM_OPERATIONS_MANAGER"))
                .andExpect(jsonPath("$.data.systemRole").value("USER"));

        // Verify database state
        User registeredUser = userRepository.findByEmail("ops.manager@farm.com").orElseThrow();
        assertEquals("Alice Operations", registeredUser.getFullName());
        assertTrue(passwordEncoder.matches("WorkerPassword123", registeredUser.getPassword()));

        FarmMember member = farmMemberRepository.findByFarmIdAndUserId(testFarm.getId(), registeredUser.getId()).orElseThrow();
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, member.getRole());
        assertEquals(MembershipStatus.APPROVED, member.getStatus());

        WorkerInvitation acceptedInv = workerInvitationRepository.findByInvitationToken(inviteToken).orElseThrow();
        assertEquals("ACCEPTED", acceptedInv.getStatus());
    }

    // ==========================================
    // 3. GOOGLE PRIMARY OWNER AUTHENTICATION TESTS
    // ==========================================

    @Test
    @DisplayName("Google login succeeds for PRIMARY_OWNER")
    void testGoogleLogin_PrimaryOwner_Success() throws Exception {
        AuthSecurityDTOs.GoogleAuthRequest request = new AuthSecurityDTOs.GoogleAuthRequest(
                "mock_" + ownerUser.getEmail(),
                "LOGIN",
                null,
                null
        );

        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentFarmRole").value("PRIMARY_OWNER"))
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    @DisplayName("Google login is strictly REJECTED for non-owner worker role")
    void testGoogleLogin_WorkerRole_Rejected() throws Exception {
        AuthSecurityDTOs.GoogleAuthRequest request = new AuthSecurityDTOs.GoogleAuthRequest(
                "mock_" + workerUser.getEmail(),
                "LOGIN",
                null,
                null
        );

        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("Google sign-in is available only for Primary Owner accounts")));
    }

    @Test
    @DisplayName("Google login is strictly REJECTED when email matches pending worker invitation")
    void testGoogleLogin_PendingWorkerInvitation_Rejected() throws Exception {
        String workerEmail = "invited.worker@domain.com";
        WorkerInvitation invitation = WorkerInvitation.builder()
                .farm(testFarm)
                .email(workerEmail)
                .phoneNumber("9555111223")
                .workerName("Pending Worker")
                .invitedRole(FarmRole.WORKER)
                .invitedBy(ownerUser.getEmail())
                .invitationToken(UUID.randomUUID().toString())
                .status("PENDING")
                .expiresAt(LocalDateTime.now().plusDays(7))
                .build();
        workerInvitationRepository.save(invitation);

        AuthSecurityDTOs.GoogleAuthRequest request = new AuthSecurityDTOs.GoogleAuthRequest(
                "mock_" + workerEmail,
                "LOGIN",
                null,
                null
        );

        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("Google sign-in is available only for Primary Owner accounts")));
    }
}
