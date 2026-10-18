package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.JoinFarmTempRequest;
import com.poultry.backend.dto.WorkerInviteRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.NotificationRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.util.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class WorkerInvitationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private com.poultry.backend.repository.WorkerInvitationRepository workerInvitationRepository;

    private User ownerUser;
    private Farm testFarm;
    private String ownerToken;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        farmMemberRepository.deleteAll();
        workerInvitationRepository.deleteAll();
        farmRepository.deleteAll();
        userRepository.deleteAll();

        // 1. Create Owner User
        ownerUser = User.builder()
                .fullName("Owner Jack")
                .email("owner.inviter@example.com")
                .phoneNumber("9876543210")
                .password(passwordEncoder.encode("OwnerPass123!"))
                .role(Role.USER)
                .isActive(true)
                .emailVerified(true)
                .build();
        ownerUser = userRepository.save(ownerUser);
        ownerToken = jwtUtils.generateToken(new CustomUserDetails(ownerUser));

        // 2. Create Test Farm with Primary Owner membership
        testFarm = Farm.builder()
                .name("Greenfield Hatchery")
                .farmUniqueId("FARM-INV-001")
                .joinCode("JOIN9999")
                .build();
        testFarm = farmRepository.save(testFarm);

        FarmMember ownerMembership = FarmMember.builder()
                .farm(testFarm)
                .user(ownerUser)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(ownerMembership);
    }

    @Test
    void testInviteWorker_Success_GeneratesTempPasswordAndPendingStatus() throws Exception {
        WorkerInviteRequest inviteRequest = WorkerInviteRequest.builder()
                .fullName("Invited Worker Bob")
                .email("bob.worker@example.com")
                .phoneNumber("9876543211")
                .role(FarmRole.WORKER)
                .build();

        mockMvc.perform(post("/api/v1/farms/{farmId}/workers/invite", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.fullName", is("Invited Worker Bob")))
                .andExpect(jsonPath("$.data.status", is("PENDING")))
                .andExpect(jsonPath("$.data.temporaryPassword", notNullValue()))
                .andExpect(jsonPath("$.data.workerId", startsWith("WRK-")));

        // Verify worker user is created with PENDING state (isActive=false, emailVerified=false)
        User createdUser = userRepository.findByEmail("bob.worker@example.com").orElseThrow();
        assertFalse(createdUser.isActive(), "Invited worker must NOT be active immediately");
        assertFalse(createdUser.isEmailVerified(), "Invited worker email must NOT be verified immediately");

        // Verify farm member is PENDING
        FarmMember createdMember = farmMemberRepository.findByFarmIdAndUserId(testFarm.getId(), createdUser.getId()).orElseThrow();
        assertEquals(MembershipStatus.PENDING, createdMember.getStatus(), "Farm membership status must be PENDING");
    }

    @Test
    void testInviteWorker_InvalidPhone_BadRequest() throws Exception {
        WorkerInviteRequest inviteRequest = WorkerInviteRequest.builder()
                .fullName("Invited Worker Bob")
                .email("bob.invalid@example.com")
                .phoneNumber("987654321000000") // 15 digits invalid
                .role(FarmRole.WORKER)
                .build();

        mockMvc.perform(post("/api/v1/farms/{farmId}/workers/invite", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    void testJoinFarmWithTempPassword_Success_ActivatesWorkerAndSendsNotifications() throws Exception {
        // Step 1: Owner invites worker
        WorkerInviteRequest inviteRequest = WorkerInviteRequest.builder()
                .fullName("Worker Alice")
                .email("alice.worker@example.com")
                .phoneNumber("9876543212")
                .role(FarmRole.WORKER)
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/farms/{farmId}/workers/invite", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        String jsonResponse = result.getResponse().getContentAsString();
        String tempPassword = objectMapper.readTree(jsonResponse).path("data").path("temporaryPassword").asText();
        String workerIdStr = objectMapper.readTree(jsonResponse).path("data").path("workerId").asText();

        // Step 2: Worker joins farm using join-farm.html credentials
        JoinFarmTempRequest joinRequest = JoinFarmTempRequest.builder()
                .farmId(testFarm.getId().toString())
                .workerId(workerIdStr)
                .temporaryPassword(tempPassword)
                .newPassword("PermanentPass123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/join-farm-temp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(joinRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.token", notNullValue()))
                .andExpect(jsonPath("$.data.user.email", is("alice.worker@example.com")));

        // Step 3: Verify worker status updated to APPROVED in DB
        User workerUser = userRepository.findByEmail("alice.worker@example.com").orElseThrow();
        FarmMember member = farmMemberRepository.findByFarmIdAndUserId(testFarm.getId(), workerUser.getId()).orElseThrow();
        assertEquals(MembershipStatus.APPROVED, member.getStatus());
        assertFalse(workerUser.isMustChangePassword());

        // Step 4: Verify notifications created for owner and worker
        List<Notification> notifications = notificationRepository.findAll();
        assertTrue(notifications.stream().anyMatch(n -> n.getTitle().contains("Worker Joined Successfully")));
        assertTrue(notifications.stream().anyMatch(n -> n.getTitle().contains("Welcome to Greenfield Hatchery")));
    }

    @Test
    void testJoinFarmWithTempPassword_InvalidPassword_Returns401() throws Exception {
        WorkerInviteRequest inviteRequest = WorkerInviteRequest.builder()
                .fullName("Worker Charlie")
                .email("charlie.worker@example.com")
                .phoneNumber("9876543213")
                .role(FarmRole.WORKER)
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/farms/{farmId}/workers/invite", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        String jsonResponse = result.getResponse().getContentAsString();
        String workerIdStr = objectMapper.readTree(jsonResponse).path("data").path("workerId").asText();

        JoinFarmTempRequest joinRequest = JoinFarmTempRequest.builder()
                .farmId(testFarm.getId().toString())
                .workerId(workerIdStr)
                .temporaryPassword("InvalidTempPass")
                .newPassword("PermanentPass123!")
                .build();

        mockMvc.perform(post("/api/v1/auth/join-farm-temp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(joinRequest)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("Invalid temporary password")));
    }

    @Test
    void testGetWorkerInvitationByToken_Success() throws Exception {
        WorkerInviteRequest inviteRequest = WorkerInviteRequest.builder()
                .fullName("Worker David")
                .email("david.worker@example.com")
                .phoneNumber("9876543214")
                .role(FarmRole.FARM_OPERATIONS_MANAGER)
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/farms/{farmId}/workers/invite", testFarm.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("invitationToken").asText();
        assertNotNull(token);

        mockMvc.perform(get("/api/v1/auth/worker/invitation")
                        .param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.workerName", is("Worker David")))
                .andExpect(jsonPath("$.data.email", is("david.worker@example.com")))
                .andExpect(jsonPath("$.data.invitedRole", is("FARM OPERATIONS MANAGER")));
    }

    @Test
    void testWorkerLookup_DetailsMismatch_ReturnsMatchingErrorMessage() throws Exception {
        WorkerInviteRequest inviteRequest = WorkerInviteRequest.builder()
                .fullName("Worker Eve")
                .email("eve.worker@example.com")
                .phoneNumber("9876543215")
                .role(FarmRole.WORKER)
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/farms/{farmId}/workers/invite", testFarm.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("invitationToken").asText();

        // Mismatched phone
        com.poultry.backend.dto.AuthSecurityDTOs.WorkerLookupRequest mismatchRequest =
                new com.poultry.backend.dto.AuthSecurityDTOs.WorkerLookupRequest(
                        token,
                        "eve.worker@example.com",
                        "9876543299" // different phone
                );

        mockMvc.perform(post("/api/v1/auth/worker/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatchRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("Your registration details do not match the invitation issued by the farm owner")));
    }

    @Test
    void testEditPendingWorker_PreservesPendingStatusAndSyncsInvitation() throws Exception {
        WorkerInviteRequest inviteRequest = WorkerInviteRequest.builder()
                .fullName("Worker Frank")
                .email("frank.worker@example.com")
                .phoneNumber("9876543216")
                .role(FarmRole.WORKER)
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/farms/{farmId}/workers/invite", testFarm.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inviteRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        Long memberId = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Owner edits worker role to FARM_OPERATIONS_MANAGER
        com.poultry.backend.dto.WorkerUpdateRequest updateRequest = com.poultry.backend.dto.WorkerUpdateRequest.builder()
                .fullName("Frank Operational")
                .phoneNumber("9876543217")
                .role(FarmRole.FARM_OPERATIONS_MANAGER)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/workers/{workerId}", testFarm.getId(), memberId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.status", is("PENDING")))
                .andExpect(jsonPath("$.data.role", is("FARM_OPERATIONS_MANAGER")));

        // Verify pending WorkerInvitation is also updated
        WorkerInvitation inv = workerInvitationRepository.findByEmailAndStatus("frank.worker@example.com", "PENDING").orElseThrow();
        assertEquals("Frank Operational", inv.getWorkerName());
        assertEquals("9876543217", inv.getPhoneNumber());
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, inv.getInvitedRole());
    }
}
