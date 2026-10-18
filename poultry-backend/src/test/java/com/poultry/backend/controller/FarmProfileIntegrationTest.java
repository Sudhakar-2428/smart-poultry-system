package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.UpdateFarmLocationRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.util.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class FarmProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    private User ownerUser;
    private User coOwnerUser;
    private User farmManagerUser;
    private User opsManagerUser;
    private User workerUser;
    private User viewerUser;
    private User otherFarmUser;

    private Farm testFarm;
    private Farm otherFarm;

    private String ownerToken;
    private String coOwnerToken;
    private String farmManagerToken;
    private String opsManagerToken;
    private String workerToken;
    private String viewerToken;
    private String otherFarmToken;

    @BeforeEach
    void setUp() {
        farmMemberRepository.deleteAll();
        farmRepository.deleteAll();
        userRepository.deleteAll();

        // 1. Primary Owner
        ownerUser = createUser("Farm Owner Sam", "owner.prof@example.com", "9555111222");
        ownerToken = jwtUtils.generateToken(new CustomUserDetails(ownerUser, "PRIMARY_OWNER"));

        // 2. Co-Owner
        coOwnerUser = createUser("Co Owner Chris", "coowner.prof@example.com", "9555222333");
        coOwnerToken = jwtUtils.generateToken(new CustomUserDetails(coOwnerUser, "CO_OWNER"));

        // 3. Farm Manager
        farmManagerUser = createUser("Manager Mike", "manager.prof@example.com", "9555333444");
        farmManagerToken = jwtUtils.generateToken(new CustomUserDetails(farmManagerUser, "FARM_MANAGER"));

        // 4. Operations Manager
        opsManagerUser = createUser("Ops Manager Olivia", "ops.prof@example.com", "9555444555");
        opsManagerToken = jwtUtils.generateToken(new CustomUserDetails(opsManagerUser, "FARM_OPERATIONS_MANAGER"));

        // 5. Worker
        workerUser = createUser("Worker Wendy", "worker.prof@example.com", "9555555666");
        workerToken = jwtUtils.generateToken(new CustomUserDetails(workerUser, "WORKER"));

        // 6. Viewer
        viewerUser = createUser("Viewer Victor", "viewer.prof@example.com", "9555666777");
        viewerToken = jwtUtils.generateToken(new CustomUserDetails(viewerUser, "VIEWER"));

        // 7. Other Farm User
        otherFarmUser = createUser("Stranger Steve", "stranger@otherfarm.com", "9555777888");
        otherFarmToken = jwtUtils.generateToken(new CustomUserDetails(otherFarmUser, "PRIMARY_OWNER"));

        // Test Farm
        testFarm = Farm.builder()
                .name("Sunrise Organic Farm")
                .farmUniqueId("FARM-PROF-001")
                .joinCode("JOIN1234")
                .email("owner.prof@example.com")
                .phone("9555111222")
                .farmAddress("123 Poultry Lane")
                .village("Green Valley")
                .district("Central District")
                .state("California")
                .country("USA")
                .pinCode("90210")
                .latitude(34.0522)
                .longitude(-118.2437)
                .locationAccuracyMeters(15.5)
                .build();
        testFarm = farmRepository.save(testFarm);

        // Other Farm
        otherFarm = Farm.builder()
                .name("Other Distant Farm")
                .farmUniqueId("FARM-OTHER-999")
                .joinCode("OTHER999")
                .email("stranger@otherfarm.com")
                .phone("9555777888")
                .farmAddress("999 Foreign Road")
                .build();
        otherFarm = farmRepository.save(otherFarm);

        // Memberships for testFarm
        addMember(testFarm, ownerUser, FarmRole.PRIMARY_OWNER);
        addMember(testFarm, coOwnerUser, FarmRole.CO_OWNER);
        addMember(testFarm, farmManagerUser, FarmRole.FARM_MANAGER);
        addMember(testFarm, opsManagerUser, FarmRole.FARM_OPERATIONS_MANAGER);
        addMember(testFarm, workerUser, FarmRole.WORKER);
        addMember(testFarm, viewerUser, FarmRole.VIEWER);

        // Membership for otherFarm
        addMember(otherFarm, otherFarmUser, FarmRole.PRIMARY_OWNER);
    }

    private User createUser(String name, String email, String phone) {
        User user = User.builder()
                .fullName(name)
                .email(email)
                .phoneNumber(phone)
                .password(passwordEncoder.encode("Secret123!"))
                .role(Role.USER)
                .isActive(true)
                .emailVerified(true)
                .build();
        return userRepository.save(user);
    }

    private void addMember(Farm farm, User user, FarmRole role) {
        FarmMember member = FarmMember.builder()
                .farm(farm)
                .user(user)
                .role(role)
                .status(MembershipStatus.APPROVED)
                .build();
        farmMemberRepository.save(member);
    }

    @Test
    @DisplayName("1. Get farm profile returns authoritative registration details")
    void testGetFarmProfile_Success_ReturnsAuthoritativeData() throws Exception {
        mockMvc.perform(get("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.farmName", is("Sunrise Organic Farm")))
                .andExpect(jsonPath("$.data.ownerName", is("Farm Owner Sam")))
                .andExpect(jsonPath("$.data.email", is("owner.prof@example.com")))
                .andExpect(jsonPath("$.data.phone", is("9555111222")))
                .andExpect(jsonPath("$.data.farmUniqueId", is("FARM-PROF-001")))
                .andExpect(jsonPath("$.data.village", is("Green Valley")))
                .andExpect(jsonPath("$.data.locationAccuracyMeters", is(15.5)));
    }

    @Test
    @DisplayName("2. PRIMARY_OWNER can update farm location details")
    void testUpdateFarmLocation_AsPrimaryOwner_Success() throws Exception {
        UpdateFarmLocationRequest updateRequest = UpdateFarmLocationRequest.builder()
                .farmAddress("456 Sunny Meadow Way")
                .village("Sunny Valley")
                .district("Placer County")
                .state("California")
                .country("USA")
                .pinCode("95603")
                .latitude(38.8951)
                .longitude(-121.0768)
                .locationAccuracyMeters(8.2)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.farmAddress", is("456 Sunny Meadow Way")))
                .andExpect(jsonPath("$.data.village", is("Sunny Valley")))
                .andExpect(jsonPath("$.data.district", is("Placer County")))
                .andExpect(jsonPath("$.data.state", is("California")))
                .andExpect(jsonPath("$.data.country", is("USA")))
                .andExpect(jsonPath("$.data.pinCode", is("95603")))
                .andExpect(jsonPath("$.data.latitude", is(38.8951)))
                .andExpect(jsonPath("$.data.longitude", is(-121.0768)))
                .andExpect(jsonPath("$.data.locationAccuracyMeters", is(8.2)));
    }

    @Test
    @DisplayName("3. CO_OWNER cannot update farm location (403 Forbidden)")
    void testUpdateFarmLocation_AsCoOwner_Returns403Forbidden() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .farmAddress("Unauthorized CoOwner Address")
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + coOwnerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("4. FARM_MANAGER cannot update farm location (403 Forbidden)")
    void testUpdateFarmLocation_AsFarmManager_Returns403Forbidden() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .farmAddress("Unauthorized Manager Address")
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + farmManagerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("5. FARM_OPERATIONS_MANAGER cannot update farm location (403 Forbidden)")
    void testUpdateFarmLocation_AsOpsManager_Returns403Forbidden() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .farmAddress("Unauthorized Ops Manager Address")
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + opsManagerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("6. WORKER cannot update farm location (403 Forbidden)")
    void testUpdateFarmLocation_AsWorker_Returns403Forbidden() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .farmAddress("Unauthorized Worker Address")
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + workerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("7. VIEWER cannot update farm location (403 Forbidden)")
    void testUpdateFarmLocation_AsViewer_Returns403Forbidden() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .farmAddress("Unauthorized Viewer Address")
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + viewerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("8. Unauthenticated user cannot update farm location")
    void testUpdateFarmLocation_Unauthenticated_Returns401or403() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .farmAddress("Anonymous Address")
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("9. User from another farm cannot update this farm (403 Forbidden)")
    void testUpdateFarmLocation_CrossFarmUser_Returns403Forbidden() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .farmAddress("Cross Farm Address")
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + otherFarmToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("10. Primary Owner can update farmName, ownerName, email, and phone via profile update while farmUniqueId remains read-only")
    void testUpdateFarmProfile_IdentityFieldsEditableByPrimaryOwner() throws Exception {
        String jsonPayloadWithIdentity = """
                {
                    "farmName": "Updated Sunrise Farm",
                    "ownerName": "Sam Updated Owner",
                    "email": "new.sam.owner@example.com",
                    "phone": "9555999888",
                    "farmAddress": "Legitimate New Address",
                    "latitude": 37.7749,
                    "longitude": -122.4194
                }
                """;

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonPayloadWithIdentity))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                // Verify farm address was updated:
                .andExpect(jsonPath("$.data.farmAddress", is("Legitimate New Address")))
                // Verify authoritative identity fields WERE updated:
                .andExpect(jsonPath("$.data.farmName", is("Updated Sunrise Farm")))
                .andExpect(jsonPath("$.data.ownerName", is("Sam Updated Owner")))
                .andExpect(jsonPath("$.data.email", is("new.sam.owner@example.com")))
                .andExpect(jsonPath("$.data.phone", is("9555999888")))
                // Farm Unique ID MUST remain unchanged
                .andExpect(jsonPath("$.data.farmUniqueId", is("FARM-PROF-001")));
    }

    @Test
    @DisplayName("10b. Invalid phone number (>10 digits, letters, or wrong prefix) is rejected with 400 Bad Request")
    void testUpdateFarmProfile_InvalidPhone_Rejected() throws Exception {
        String invalidPayload = """
                {
                    "farmName": "Updated Sunrise Farm",
                    "ownerName": "Sam Updated Owner",
                    "email": "new.sam.owner@example.com",
                    "phone": "987654321000000"
                }
                """;

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("11. Invalid latitude (>90 or <-90) is rejected with 400 Bad Request")
    void testUpdateFarmLocation_InvalidLatitude_Rejected() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .latitude(95.0)
                .longitude(-120.0)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("12. Invalid longitude (>180 or <-180) is rejected with 400 Bad Request")
    void testUpdateFarmLocation_InvalidLongitude_Rejected() throws Exception {
        UpdateFarmLocationRequest req = UpdateFarmLocationRequest.builder()
                .latitude(35.0)
                .longitude(195.0)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/profile", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("13. Upload and remove farm logo succeeds for Primary Owner")
    void testUploadAndRemoveFarmLogo_Success() throws Exception {
        MockMultipartFile logoFile = new MockMultipartFile(
                "file",
                "farm_logo.png",
                MediaType.IMAGE_PNG_VALUE,
                "dummy logo content".getBytes()
        );

        mockMvc.perform(multipart("/api/v1/farms/{farmId}/logo", testFarm.getId())
                .file(logoFile)
                .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.logoUrl", startsWith("data:image/png;base64,")));

        // Remove Logo
        mockMvc.perform(delete("/api/v1/farms/{farmId}/logo", testFarm.getId())
                .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.logoUrl", nullValue()));
    }
}
