package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.AuthResponse;
import com.poultry.backend.dto.AuthSecurityDTOs;
import com.poultry.backend.dto.LoginRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.repository.WorkerInvitationRepository;
import com.poultry.backend.security.GoogleOAuthConfigValidator;
import com.poultry.backend.service.AuthService;
import com.poultry.backend.util.JwtUtils;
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

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class GoogleAuthSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private WorkerInvitationRepository workerInvitationRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private GoogleOAuthConfigValidator configValidator;

    @Autowired
    private ObjectMapper objectMapper;

    private User primaryOwnerUser;
    private Farm testFarm;

    @BeforeEach
    void setUp() {
        workerInvitationRepository.deleteAll();
        farmMemberRepository.deleteAll();
        farmRepository.deleteAll();
        userRepository.deleteAll();

        // 1. Create a test farm
        testFarm = Farm.builder()
                .name("Greenfield Hatchery")
                .farmAddress("100 Farm Lane, Rural Valley")
                .build();
        testFarm = farmRepository.save(testFarm);

        // 2. Create existing Primary Owner
        primaryOwnerUser = User.builder()
                .fullName("Sudhakar Owner")
                .email("sudhakar.owner@example.com")
                .phoneNumber("9876543210")
                .password(passwordEncoder.encode("Secret123!"))
                .role(Role.USER)
                .googleId("google-sub-sudhakar-12345")
                .authProvider("GOOGLE")
                .emailVerified(true)
                .isActive(true)
                .build();
        primaryOwnerUser = userRepository.save(primaryOwnerUser);

        FarmMember ownerMember = FarmMember.builder()
                .farm(testFarm)
                .user(primaryOwnerUser)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(ownerMember);
    }

    @Test
    @DisplayName("TEST 1: Existing Primary Owner Google login succeeds")
    void testExistingPrimaryOwnerGoogleLoginSucceeds() {
        AuthResponse response = authService.processGoogleOidc(
                "google-sub-sudhakar-12345",
                "sudhakar.owner@example.com",
                "Sudhakar Owner",
                "LOGIN",
                null,
                null
        );

        assertNotNull(response);
        assertNotNull(response.getToken());
        assertEquals("PRIMARY_OWNER", response.getCurrentFarmRole());
        assertEquals("sudhakar.owner@example.com", response.getUser().getEmail());
    }

    @Test
    @DisplayName("TEST 2: New Google user generates valid signup token for completion")
    void testNewGoogleUserGeneratesValidSignupToken() {
        String newEmail = "new.owner@example.com";
        String googleSub = "google-sub-new-98765";
        String fullName = "New Owner";

        String signupToken = jwtUtils.generateGoogleSignupToken(newEmail, googleSub, fullName);
        assertNotNull(signupToken);
        assertTrue(jwtUtils.validateGoogleSignupToken(signupToken, newEmail, googleSub));
        assertFalse(jwtUtils.validateGoogleSignupToken(signupToken, "wrong@example.com", googleSub));
    }

    @Test
    @DisplayName("TEST 3: New Google user can complete farm creation and become PRIMARY_OWNER")
    void testNewGoogleUserCompleteFarmCreation() throws Exception {
        String newEmail = "alex.google@example.com";
        String googleSub = "google-sub-alex-555";
        String signupToken = jwtUtils.generateGoogleSignupToken(newEmail, googleSub, "Alex Google");

        AuthSecurityDTOs.GoogleCompleteSignupRequest request = AuthSecurityDTOs.GoogleCompleteSignupRequest.builder()
                .email(newEmail)
                .googleSub(googleSub)
                .fullName("Alex Google")
                .phoneNumber("9123456789")
                .farmName("Alex Organic Poultry")
                .farmAddress("45 Sunshine Road")
                .signupToken(signupToken)
                .build();

        mockMvc.perform(post("/api/v1/auth/google/complete-signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.currentFarmRole").value("PRIMARY_OWNER"))
                .andExpect(jsonPath("$.data.user.email").value(newEmail));

        // Verify user and farm persisted in database
        User createdUser = userRepository.findByEmail(newEmail).orElse(null);
        assertNotNull(createdUser);
        assertEquals("GOOGLE", createdUser.getAuthProvider());
        assertEquals(googleSub, createdUser.getGoogleId());

        var memberships = farmMemberRepository.findByUserId(createdUser.getId());
        assertEquals(1, memberships.size());
        assertEquals(FarmRole.PRIMARY_OWNER, memberships.get(0).getRole());
        assertEquals(MembershipStatus.APPROVED, memberships.get(0).getStatus());
    }

    @Test
    @DisplayName("TEST 4 & 5: Existing Primary Owner choosing Google does not create duplicate user or duplicate farm")
    void testExistingPrimaryOwnerDoesNotCreateDuplicateUserOrFarm() {
        long initialUserCount = userRepository.count();
        long initialFarmCount = farmRepository.count();

        // Login via Google
        AuthResponse response = authService.processGoogleOidc(
                "google-sub-sudhakar-12345",
                "sudhakar.owner@example.com",
                "Sudhakar Owner",
                "LOGIN",
                null,
                null
        );

        assertNotNull(response.getToken());
        assertEquals(initialUserCount, userRepository.count(), "User count must not increase");
        assertEquals(initialFarmCount, farmRepository.count(), "Farm count must not increase");
    }

    @Test
    @DisplayName("TEST 6: Existing worker Google login is rejected")
    void testExistingWorkerGoogleLoginIsRejected() {
        // Create worker user
        User worker = User.builder()
                .fullName("Worker Bob")
                .email("bob.worker@example.com")
                .phoneNumber("9811111111")
                .password(passwordEncoder.encode("WorkerPass1!"))
                .role(Role.USER)
                .emailVerified(true)
                .isActive(true)
                .build();
        worker = userRepository.save(worker);

        FarmMember workerMember = FarmMember.builder()
                .farm(testFarm)
                .user(worker)
                .role(FarmRole.WORKER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(workerMember);

        // Worker attempting Google login must be rejected!
        assertThrows(Exception.class, () -> {
            authService.processGoogleOidc(
                    "google-sub-bob-9999",
                    "bob.worker@example.com",
                    "Worker Bob",
                    "LOGIN",
                    null,
                    null
            );
        });
    }

    @Test
    @DisplayName("TEST 7: FARM_MANAGER Google login is rejected")
    void testFarmManagerGoogleLoginIsRejected() {
        User manager = User.builder()
                .fullName("Manager Mike")
                .email("mike.manager@example.com")
                .phoneNumber("9822222222")
                .password(passwordEncoder.encode("ManagerPass1!"))
                .role(Role.USER)
                .emailVerified(true)
                .isActive(true)
                .build();
        manager = userRepository.save(manager);

        FarmMember managerMember = FarmMember.builder()
                .farm(testFarm)
                .user(manager)
                .role(FarmRole.FARM_MANAGER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(managerMember);

        assertThrows(Exception.class, () -> {
            authService.processGoogleOidc(
                    "google-sub-mike-8888",
                    "mike.manager@example.com",
                    "Manager Mike",
                    "LOGIN",
                    null,
                    null
            );
        });
    }

    @Test
    @DisplayName("TEST 8: FARM_OPERATIONS_MANAGER Google login is rejected")
    void testFarmOperationsManagerGoogleLoginIsRejected() {
        User opsManager = User.builder()
                .fullName("Ops Oliver")
                .email("oliver.ops@example.com")
                .phoneNumber("9833333333")
                .password(passwordEncoder.encode("OpsPass123!"))
                .role(Role.USER)
                .emailVerified(true)
                .isActive(true)
                .build();
        opsManager = userRepository.save(opsManager);

        FarmMember opsMember = FarmMember.builder()
                .farm(testFarm)
                .user(opsManager)
                .role(FarmRole.FARM_OPERATIONS_MANAGER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(opsMember);

        assertThrows(Exception.class, () -> {
            authService.processGoogleOidc(
                    "google-sub-oliver-7777",
                    "oliver.ops@example.com",
                    "Ops Oliver",
                    "LOGIN",
                    null,
                    null
            );
        });
    }

    @Test
    @DisplayName("TEST 9: Pending worker invitation cannot be converted into Google account")
    void testPendingWorkerInvitationCannotBeConvertedIntoGoogleAccount() {
        WorkerInvitation invitation = WorkerInvitation.builder()
                .email("invited.worker@example.com")
                .workerName("Invited Worker")
                .phoneNumber("9999988888")
                .farm(testFarm)
                .invitedRole(FarmRole.WORKER)
                .invitationToken("inv-token-12345")
                .invitedBy(primaryOwnerUser.getEmail())
                .expiresAt(LocalDateTime.now().plusDays(7))
                .status("PENDING")
                .isEmailVerified(false)
                .build();
        workerInvitationRepository.save(invitation);

        assertThrows(Exception.class, () -> {
            authService.processGoogleOidc(
                    "google-sub-inv-9999",
                    "invited.worker@example.com",
                    "Invited Worker",
                    "LOGIN",
                    null,
                    null
            );
        });
    }

    @Test
    @DisplayName("TEST 10: Google Complete Signup rejects invalid phone number")
    void testGoogleCompleteSignup_InvalidPhone_Rejected() throws Exception {
        String newEmail = "invalidphone.owner@example.com";
        String googleSub = "google-sub-invalid-phone-123";
        String signupToken = jwtUtils.generateGoogleSignupToken(newEmail, googleSub, "Invalid Phone Owner");

        AuthSecurityDTOs.GoogleCompleteSignupRequest request = AuthSecurityDTOs.GoogleCompleteSignupRequest.builder()
                .email(newEmail)
                .googleSub(googleSub)
                .fullName("Invalid Phone Owner")
                .phoneNumber("987654321000000") // 15 digits invalid
                .farmName("Invalid Phone Farm")
                .farmAddress("45 Sunshine Road")
                .signupToken(signupToken)
                .build();

        mockMvc.perform(post("/api/v1/auth/google/complete-signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("TEST 11: Mismatched Google subject ID is rejected")
    void testMismatchedGoogleSubjectIdIsRejected() {
        // primaryOwnerUser is linked with google-sub-sudhakar-12345
        assertThrows(Exception.class, () -> {
            authService.processGoogleOidc(
                    "DIFFERENT-GOOGLE-SUB-HACKER",
                    "sudhakar.owner@example.com",
                    "Sudhakar Owner",
                    "LOGIN",
                    null,
                    null
            );
        });
    }

    @Test
    @DisplayName("TEST 11: Unverified Google email is rejected")
    void testUnverifiedGoogleEmailIsRejected() {
        assertThrows(Exception.class, () -> {
            authService.processGoogleOidc(
                    "google-sub-fake",
                    "", // blank or unverified email
                    "Fake User",
                    "LOGIN",
                    null,
                    null
            );
        });
    }

    @Test
    @DisplayName("TEST 12 & 13: Missing or placeholder GOOGLE_CLIENT_ID is detected and checked safely")
    void testMissingGoogleClientIdDetected() {
        assertNotNull(configValidator);
        // Under test profile without real Google Cloud credentials, isConfigured should be false
        boolean configured = configValidator.isConfigured();
        // Check that validator reports status cleanly without NPE
        assertFalse(configured);
    }

    @Test
    @DisplayName("TEST 14: Password login continues working for Primary Owner")
    void testPasswordLoginContinuesWorking() {
        LoginRequest loginRequest = new LoginRequest("sudhakar.owner@example.com", "Secret123!");
        AuthResponse loginResponse = authService.login(loginRequest);

        assertNotNull(loginResponse);
        assertNotNull(loginResponse.getToken());
        assertEquals("PRIMARY_OWNER", loginResponse.getCurrentFarmRole());
    }

    @Test
    @DisplayName("TEST 15: Forgot password continues working")
    void testForgotPasswordContinuesWorking() throws Exception {
        AuthSecurityDTOs.ForgotPasswordRequest req = new AuthSecurityDTOs.ForgotPasswordRequest("sudhakar.owner@example.com");

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("TEST 16: OAuth status endpoint returns configured status")
    void testOAuthStatusEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/auth/oauth2/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.googleConfigured").value(false));
    }
}
