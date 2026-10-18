package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.LifecycleRulesDTOs.UpdateFarmLifecycleRulesRequest;
import com.poultry.backend.dto.MasterDataDTOs.CreateMasterDataRequest;
import com.poultry.backend.dto.MasterDataDTOs.UpdateMasterDataRequest;
import com.poultry.backend.dto.MasterDataDTOs.UpdateWorkerPermissionRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import com.poultry.backend.security.CustomUserDetails;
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
public class FarmMasterDataAndPermissionsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private FarmMasterDataRepository masterDataRepository;

    @Autowired
    private ConfigurationAuditLogRepository auditLogRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    private Farm farm1;
    private Farm farm2;
    private User ownerUser;
    private User managerUser;
    private User workerUser;
    private FarmMember ownerMember;
    private FarmMember managerMember;
    private FarmMember workerMember;

    private String ownerToken;
    private String managerToken;
    private String workerToken;

    @BeforeEach
    void setUp() {
        // Setup Farm 1
        farm1 = farmRepository.save(Farm.builder()
                .name("Alpha Poultry Farm")
                .farmUniqueId("ALPHA-001")
                .joinCode("JOIN-A1")
                .build());

        // Setup Farm 2 for isolation testing
        farm2 = farmRepository.save(Farm.builder()
                .name("Beta Poultry Farm")
                .farmUniqueId("BETA-002")
                .joinCode("JOIN-B2")
                .build());

        // Setup Owner
        ownerUser = userRepository.save(User.builder()
                .fullName("Primary Owner John")
                .email("owner.john@alphapoultry.com")
                .phoneNumber("9876500001")
                .password(passwordEncoder.encode("OwnerPass123!"))
                .role(Role.USER)
                .isActive(true)
                .build());
        ownerToken = jwtUtils.generateToken(new CustomUserDetails(ownerUser));
        ownerMember = farmMemberRepository.save(FarmMember.builder()
                .farm(farm1)
                .user(ownerUser)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build());

        // Setup Manager
        managerUser = userRepository.save(User.builder()
                .fullName("Manager Ravi")
                .email("manager.ravi@alphapoultry.com")
                .phoneNumber("9876500002")
                .password(passwordEncoder.encode("ManagerPass123!"))
                .role(Role.USER)
                .isActive(true)
                .build());
        managerToken = jwtUtils.generateToken(new CustomUserDetails(managerUser));
        managerMember = farmMemberRepository.save(FarmMember.builder()
                .farm(farm1)
                .user(managerUser)
                .role(FarmRole.FARM_MANAGER)
                .status(MembershipStatus.APPROVED)
                .canManageMasterData(false)
                .canManageLifecycleSettings(false)
                .build());

        // Setup Worker
        workerUser = userRepository.save(User.builder()
                .fullName("Worker Kumar")
                .email("worker.kumar@alphapoultry.com")
                .phoneNumber("9876500003")
                .password(passwordEncoder.encode("WorkerPass123!"))
                .role(Role.USER)
                .isActive(true)
                .build());
        workerToken = jwtUtils.generateToken(new CustomUserDetails(workerUser));
        workerMember = farmMemberRepository.save(FarmMember.builder()
                .farm(farm1)
                .user(workerUser)
                .role(FarmRole.WORKER)
                .status(MembershipStatus.APPROVED)
                .build());
    }

    @Test
    @DisplayName("1. Primary Owner can fetch and seed master data across 12 categories")
    void testMasterDataDefaultSeedingAndListing() throws Exception {
        mockMvc.perform(get("/api/v1/farms/{farmId}/master-data", farm1.getId())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data", hasSize(greaterThan(30))));
    }

    @Test
    @DisplayName("2. Primary Owner can add custom chicken breed Kari Kozhi")
    void testOwnerAddCustomBreed() throws Exception {
        CreateMasterDataRequest request = CreateMasterDataRequest.builder()
                .category(MasterDataCategory.BREED)
                .parentCategory("Country Chicken")
                .name("Kari Kozhi")
                .code("KARI_KOZHI")
                .description("Indigenous hardy black-meat country chicken")
                .sortOrder(5)
                .build();

        mockMvc.perform(post("/api/v1/farms/{farmId}/master-data", farm1.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.name", is("Kari Kozhi")))
                .andExpect(jsonPath("$.data.category", is("BREED")))
                .andExpect(jsonPath("$.data.status", is("ACTIVE")));

        // Verify duplicate prevention
        mockMvc.perform(post("/api/v1/farms/{farmId}/master-data", farm1.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("3. Breed can be disabled and disappears from active-only listings")
    void testToggleBreedStatus() throws Exception {
        // First retrieve breed list
        mockMvc.perform(get("/api/v1/farms/{farmId}/master-data", farm1.getId())
                        .param("category", "BREED")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        List<FarmMasterData> breeds = masterDataRepository.findByFarmIdAndCategoryOrderBySortOrderAscNameAsc(farm1.getId(), MasterDataCategory.BREED);
        assertFalse(breeds.isEmpty());
        FarmMasterData targetBreed = breeds.get(0);

        // Toggle to INACTIVE
        mockMvc.perform(patch("/api/v1/farms/{farmId}/master-data/{id}/toggle-status", farm1.getId(), targetBreed.getId())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("INACTIVE")));

        // Active only listing must not include targetBreed
        mockMvc.perform(get("/api/v1/farms/{farmId}/master-data", farm1.getId())
                        .param("category", "BREED")
                        .param("activeOnly", "true")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", not(hasItem(targetBreed.getId().intValue()))));
    }

    @Test
    @DisplayName("4. Farm Manager without permissions is rejected with 403 Forbidden")
    void testManagerWithoutPermissionsDenied() throws Exception {
        CreateMasterDataRequest mdRequest = CreateMasterDataRequest.builder()
                .category(MasterDataCategory.FEED_TYPE)
                .name("Super Starter Mash")
                .build();

        // Master Data write denied
        mockMvc.perform(post("/api/v1/farms/{farmId}/master-data", farm1.getId())
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mdRequest)))
                .andExpect(status().isForbidden());

        // Lifecycle Settings write denied
        UpdateFarmLifecycleRulesRequest lcRequest = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(21)
                .hatchingAutoCompletionDays(25)
                .chickSeparationDays(40)
                .genderIdentificationDays(35)
                .pairingToEggLayingDays(3)
                .naturalHatchingEggThreshold(8)
                .brooderDays(10)
                .chickGrowthDays(120)
                .adultTransitionDays(120)
                .minimumPairingAgeDays(180)
                .feedStarterGrams(20)
                .feedGrowerGrams(50)
                .feedLayerGrams(110)
                .feedBreederGrams(120)
                .feedRoosterGrams(130)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/lifecycle-settings", farm1.getId())
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lcRequest)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("5. Primary Owner grants permissions, Manager modifies data, Owner is notified, Audit logged")
    void testOwnerGrantsPermissionsAndManagerActionNotifiesOwner() throws Exception {
        // 1. Owner grants MANAGE_MASTER_DATA
        UpdateWorkerPermissionRequest permRequest = UpdateWorkerPermissionRequest.builder()
                .canManageMasterData(true)
                .canManageLifecycleSettings(false)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/workers/{workerId}/permissions", farm1.getId(), managerMember.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(permRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canManageMasterData", is(true)))
                .andExpect(jsonPath("$.data.canManageLifecycleSettings", is(false)));

        // 2. Manager adds custom feed type
        CreateMasterDataRequest feedReq = CreateMasterDataRequest.builder()
                .category(MasterDataCategory.FEED_TYPE)
                .parentCategory("Starter Feed")
                .name("Organic Chick Crumble")
                .unit("kg")
                .build();

        mockMvc.perform(post("/api/v1/farms/{farmId}/master-data", farm1.getId())
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(feedReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name", is("Organic Chick Crumble")));

        // 3. Verify in-app Notification was created for Primary Owner
        List<Notification> notifications = notificationRepository.findAll();
        boolean foundOwnerNotif = notifications.stream().anyMatch(n ->
                n.getFarmId().equals(farm1.getId()) &&
                n.getTitle().contains("Master Data Updated") &&
                n.getMessage().contains("Organic Chick Crumble"));
        assertTrue(foundOwnerNotif, "Owner must receive in-app notification for manager's master data update");

        // 4. Verify Configuration Audit Log was created
        List<ConfigurationAuditLog> logs = auditLogRepository.findByFarmIdOrderByCreatedAtDesc(farm1.getId());
        boolean foundAudit = logs.stream().anyMatch(l ->
                "Organic Chick Crumble".equals(l.getEntityName()) &&
                "CREATE".equals(l.getOperationType()) &&
                "MANAGE_MASTER_DATA".equals(l.getPermissionUsed()));
        assertTrue(foundAudit, "Audit log must record manager creation with MANAGE_MASTER_DATA");

        // 5. Manager still cannot update lifecycle settings
        UpdateFarmLifecycleRulesRequest lcRequest = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(21)
                .hatchingAutoCompletionDays(25)
                .chickSeparationDays(40)
                .genderIdentificationDays(35)
                .pairingToEggLayingDays(3)
                .naturalHatchingEggThreshold(8)
                .brooderDays(10)
                .chickGrowthDays(120)
                .adultTransitionDays(120)
                .minimumPairingAgeDays(180)
                .feedStarterGrams(20)
                .feedGrowerGrams(50)
                .feedLayerGrams(110)
                .feedBreederGrams(120)
                .feedRoosterGrams(130)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/lifecycle-settings", farm1.getId())
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lcRequest)))
                .andExpect(status().isForbidden());

        // 6. Owner now grants MANAGE_LIFECYCLE_SETTINGS as well
        permRequest.setCanManageLifecycleSettings(true);
        mockMvc.perform(put("/api/v1/farms/{farmId}/workers/{workerId}/permissions", farm1.getId(), managerMember.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(permRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canManageLifecycleSettings", is(true)));

        // 7. Manager can now update lifecycle settings
        mockMvc.perform(put("/api/v1/farms/{farmId}/lifecycle-settings", farm1.getId())
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lcRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chickSeparationDays", is(40)));

        // 8. Verify Owner notification for Lifecycle change
        notifications = notificationRepository.findAll();
        boolean foundLifecycleNotif = notifications.stream().anyMatch(n ->
                n.getFarmId().equals(farm1.getId()) &&
                n.getTitle().contains("Lifecycle Setting Updated") &&
                n.getMessage().contains("Chick Separation Eligibility"));
        assertTrue(foundLifecycleNotif, "Owner must receive in-app notification for manager's lifecycle update");
    }

    @Test
    @DisplayName("6. Manager cannot elevate own permissions and Farm 2 cannot modify Farm 1")
    void testSecurityEnforcementAndFarmIsolation() throws Exception {
        // Manager attempts to elevate self
        UpdateWorkerPermissionRequest hackRequest = UpdateWorkerPermissionRequest.builder()
                .canManageMasterData(true)
                .canManageLifecycleSettings(true)
                .build();

        mockMvc.perform(put("/api/v1/farms/{farmId}/workers/{workerId}/permissions", farm1.getId(), managerMember.getId())
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(hackRequest)))
                .andExpect(status().isForbidden());

        // Worker attempts to view audit logs
        mockMvc.perform(get("/api/v1/farms/{farmId}/configuration-audit-logs", farm1.getId())
                        .header("Authorization", "Bearer " + workerToken))
                .andExpect(status().isForbidden());

        // Owner from Farm 1 cannot update Farm 2
        mockMvc.perform(post("/api/v1/farms/{farmId}/master-data", farm2.getId())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(CreateMasterDataRequest.builder()
                                .category(MasterDataCategory.BREED)
                                .name("Illegal Breed")
                                .build())))
                .andExpect(status().isForbidden());
    }
}
