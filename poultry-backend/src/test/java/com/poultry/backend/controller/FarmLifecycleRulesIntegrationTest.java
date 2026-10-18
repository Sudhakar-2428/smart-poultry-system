package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.LifecycleRulesDTOs.FarmLifecycleRulesResponse;
import com.poultry.backend.dto.LifecycleRulesDTOs.UpdateFarmLifecycleRulesRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.FarmLifecycleSettingRepository;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.FarmLifecycleRulesService;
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

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class FarmLifecycleRulesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private FarmLifecycleSettingRepository settingRepository;

    @Autowired
    private FarmLifecycleRulesService lifecycleRulesService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    private Farm farm1;
    private Farm farm2;
    private User owner1;
    private User worker1;
    private User owner2;
    private String owner1Token;
    private String worker1Token;
    private String owner2Token;

    @BeforeEach
    void setUp() {
        settingRepository.deleteAll();
        farmMemberRepository.deleteAll();
        farmRepository.deleteAll();
        userRepository.deleteAll();

        // Farm 1
        farm1 = farmRepository.save(Farm.builder()
                .name("Sunrise Poultry")
                .farmUniqueId("FARM-001")
                .joinCode("JOIN1111")
                .build());

        owner1 = userRepository.save(User.builder()
                .fullName("Owner One")
                .email("owner1@poultry.test")
                .phoneNumber("9000000001")
                .password(passwordEncoder.encode("Secret123!"))
                .role(Role.USER)
                .isActive(true)
                .build());

        farmMemberRepository.save(FarmMember.builder()
                .farm(farm1)
                .user(owner1)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build());
        owner1Token = jwtUtils.generateToken(new CustomUserDetails(owner1, "PRIMARY_OWNER"));

        worker1 = userRepository.save(User.builder()
                .fullName("Worker One")
                .email("worker1@poultry.test")
                .phoneNumber("9000000002")
                .password(passwordEncoder.encode("Secret123!"))
                .role(Role.USER)
                .isActive(true)
                .build());

        farmMemberRepository.save(FarmMember.builder()
                .farm(farm1)
                .user(worker1)
                .role(FarmRole.WORKER)
                .status(MembershipStatus.APPROVED)
                .build());
        worker1Token = jwtUtils.generateToken(new CustomUserDetails(worker1, "WORKER"));

        // Farm 2
        farm2 = farmRepository.save(Farm.builder()
                .name("Valley Farm")
                .farmUniqueId("FARM-002")
                .joinCode("JOIN2222")
                .build());

        owner2 = userRepository.save(User.builder()
                .fullName("Owner Two")
                .email("owner2@poultry.test")
                .phoneNumber("9000000003")
                .password(passwordEncoder.encode("Secret123!"))
                .role(Role.USER)
                .isActive(true)
                .build());

        farmMemberRepository.save(FarmMember.builder()
                .farm(farm2)
                .user(owner2)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build());
        owner2Token = jwtUtils.generateToken(new CustomUserDetails(owner2, "PRIMARY_OWNER"));
    }

    @Test
    @DisplayName("GET /api/v1/farm/lifecycle-rules returns 200 with default rules")
    void testGetDefaultLifecycleRules() throws Exception {
        mockMvc.perform(get("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + owner1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.eggIncubationDays", is(21)))
                .andExpect(jsonPath("$.data.hatchingAutoCompletionDays", is(25)))
                .andExpect(jsonPath("$.data.chickSeparationDays", is(35)))
                .andExpect(jsonPath("$.data.genderIdentificationDays", is(35)))
                .andExpect(jsonPath("$.data.pairingToEggLayingDays", is(3)))
                .andExpect(jsonPath("$.data.naturalHatchingEggThreshold", is(8)))
                .andExpect(jsonPath("$.data.brooderDays", is(10)))
                .andExpect(jsonPath("$.data.chickGrowthDays", is(120)))
                .andExpect(jsonPath("$.data.adultTransitionDays", is(120)))
                .andExpect(jsonPath("$.data.minimumPairingAgeDays", is(180)))
                .andExpect(jsonPath("$.data.isEditable", is(true)));
    }

    @Test
    @DisplayName("GET /api/v1/farm/lifecycle-rules by WORKER returns isEditable=false")
    void testGetLifecycleRulesAsWorker() throws Exception {
        mockMvc.perform(get("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.isEditable", is(false)));
    }

    @Test
    @DisplayName("PUT /api/v1/farm/lifecycle-rules by PRIMARY_OWNER updates all 10 settings")
    void testUpdateLifecycleRulesAsOwner() throws Exception {
        UpdateFarmLifecycleRulesRequest request = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(22)
                .hatchingAutoCompletionDays(26)
                .chickSeparationDays(40)
                .genderIdentificationDays(42)
                .pairingToEggLayingDays(4)
                .naturalHatchingEggThreshold(10)
                .brooderDays(12)
                .chickGrowthDays(130)
                .adultTransitionDays(130)
                .minimumPairingAgeDays(190)
                .feedStarterGrams(45)
                .feedGrowerGrams(80)
                .feedLayerGrams(110)
                .feedBreederGrams(130)
                .feedRoosterGrams(120)
                .build();

        mockMvc.perform(put("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + owner1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.eggIncubationDays", is(22)))
                .andExpect(jsonPath("$.data.hatchingAutoCompletionDays", is(26)))
                .andExpect(jsonPath("$.data.chickSeparationDays", is(40)))
                .andExpect(jsonPath("$.data.genderIdentificationDays", is(42)))
                .andExpect(jsonPath("$.data.pairingToEggLayingDays", is(4)))
                .andExpect(jsonPath("$.data.naturalHatchingEggThreshold", is(10)))
                .andExpect(jsonPath("$.data.brooderDays", is(12)))
                .andExpect(jsonPath("$.data.chickGrowthDays", is(130)))
                .andExpect(jsonPath("$.data.adultTransitionDays", is(130)))
                .andExpect(jsonPath("$.data.minimumPairingAgeDays", is(190)));

        // Verify service immediately returns the updated value from cache / db
        assertEquals(22, lifecycleRulesService.getEggIncubationDays(farm1.getId()));
        assertEquals(26, lifecycleRulesService.getHatchingAutoCompletionDays(farm1.getId()));
        assertEquals(40, lifecycleRulesService.getChickSeparationDays(farm1.getId()));
        assertEquals(42, lifecycleRulesService.getGenderIdentificationDays(farm1.getId()));
        assertEquals(4, lifecycleRulesService.getPairingToEggLayingDays(farm1.getId()));
        assertEquals(10, lifecycleRulesService.getNaturalHatchingEggThreshold(farm1.getId()));
        assertEquals(12, lifecycleRulesService.getBrooderDays(farm1.getId()));
        assertEquals(130, lifecycleRulesService.getChickGrowthDays(farm1.getId()));
        assertEquals(130, lifecycleRulesService.getAdultTransitionDays(farm1.getId()));
        assertEquals(190, lifecycleRulesService.getMinimumPairingAgeDays(farm1.getId()));
    }

    @Test
    @DisplayName("PUT /api/v1/farm/lifecycle-rules by WORKER returns 403 Forbidden")
    void testUpdateLifecycleRulesAsWorkerForbidden() throws Exception {
        UpdateFarmLifecycleRulesRequest request = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(22)
                .hatchingAutoCompletionDays(26)
                .chickSeparationDays(40)
                .genderIdentificationDays(42)
                .pairingToEggLayingDays(4)
                .naturalHatchingEggThreshold(10)
                .brooderDays(12)
                .chickGrowthDays(130)
                .adultTransitionDays(130)
                .minimumPairingAgeDays(190)
                .feedStarterGrams(45)
                .feedGrowerGrams(80)
                .feedLayerGrams(110)
                .feedBreederGrams(130)
                .feedRoosterGrams(120)
                .build();

        mockMvc.perform(put("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + worker1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PUT /api/v1/farm/lifecycle-rules with invalid logical relations returns 400 Bad Request")
    void testUpdateLifecycleRulesValidationFailures() throws Exception {
        // hatchingAutoCompletionDays < eggIncubationDays (auto 18 < incubation 21)
        UpdateFarmLifecycleRulesRequest invalidRequest = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(21)
                .hatchingAutoCompletionDays(18)
                .chickSeparationDays(35)
                .genderIdentificationDays(35)
                .pairingToEggLayingDays(3)
                .naturalHatchingEggThreshold(8)
                .brooderDays(10)
                .chickGrowthDays(120)
                .adultTransitionDays(120)
                .minimumPairingAgeDays(180)
                .feedStarterGrams(45)
                .feedGrowerGrams(80)
                .feedLayerGrams(110)
                .feedBreederGrams(130)
                .feedRoosterGrams(120)
                .build();

        mockMvc.perform(put("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + owner1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));

        // adultTransitionDays < chickGrowthDays (adult 100 < chick 120)
        UpdateFarmLifecycleRulesRequest invalidAdultRequest = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(21)
                .hatchingAutoCompletionDays(25)
                .chickSeparationDays(35)
                .genderIdentificationDays(35)
                .pairingToEggLayingDays(3)
                .naturalHatchingEggThreshold(8)
                .brooderDays(10)
                .chickGrowthDays(120)
                .adultTransitionDays(100)
                .minimumPairingAgeDays(180)
                .feedStarterGrams(45)
                .feedGrowerGrams(80)
                .feedLayerGrams(110)
                .feedBreederGrams(130)
                .feedRoosterGrams(120)
                .build();

        mockMvc.perform(put("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + owner1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidAdultRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Cross-Farm Isolation: Farm 1 settings update does NOT affect Farm 2 settings")
    void testCrossFarmIsolation() throws Exception {
        // Update Farm 1 to 24 incubation days and 12 threshold
        UpdateFarmLifecycleRulesRequest requestFarm1 = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(24)
                .hatchingAutoCompletionDays(28)
                .chickSeparationDays(40)
                .genderIdentificationDays(40)
                .pairingToEggLayingDays(5)
                .naturalHatchingEggThreshold(12)
                .brooderDays(14)
                .chickGrowthDays(125)
                .adultTransitionDays(125)
                .minimumPairingAgeDays(185)
                .feedStarterGrams(45)
                .feedGrowerGrams(80)
                .feedLayerGrams(110)
                .feedBreederGrams(130)
                .feedRoosterGrams(120)
                .build();

        mockMvc.perform(put("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + owner1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestFarm1)))
                .andExpect(status().isOk());

        // Farm 2 should still return default settings
        mockMvc.perform(get("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + owner2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eggIncubationDays", is(21)))
                .andExpect(jsonPath("$.data.naturalHatchingEggThreshold", is(8)))
                .andExpect(jsonPath("$.data.pairingToEggLayingDays", is(3)));

        // Direct service check
        assertEquals(24, lifecycleRulesService.getEggIncubationDays(farm1.getId()));
        assertEquals(21, lifecycleRulesService.getEggIncubationDays(farm2.getId()));
        assertEquals(12, lifecycleRulesService.getNaturalHatchingEggThreshold(farm1.getId()));
        assertEquals(8, lifecycleRulesService.getNaturalHatchingEggThreshold(farm2.getId()));
    }

    @Test
    @DisplayName("Workflow Engine: All 10 settings immediately govern workflows upon save and persist to DB")
    void testWorkflowImpact_ImmediatelyGovernsWorkflowsWithoutRestart() throws Exception {
        // 1. Initial defaults verification across all 10 rules
        assertEquals(21, lifecycleRulesService.getEggIncubationDays(farm1.getId()));
        assertEquals(25, lifecycleRulesService.getHatchingAutoCompletionDays(farm1.getId()));
        assertEquals(35, lifecycleRulesService.getChickSeparationDays(farm1.getId()));
        assertEquals(35, lifecycleRulesService.getGenderIdentificationDays(farm1.getId()));
        assertEquals(3, lifecycleRulesService.getPairingToEggLayingDays(farm1.getId()));
        assertEquals(8, lifecycleRulesService.getNaturalHatchingEggThreshold(farm1.getId()));
        assertEquals(10, lifecycleRulesService.getBrooderDays(farm1.getId()));
        assertEquals(120, lifecycleRulesService.getChickGrowthDays(farm1.getId()));
        assertEquals(120, lifecycleRulesService.getAdultTransitionDays(farm1.getId()));
        assertEquals(180, lifecycleRulesService.getMinimumPairingAgeDays(farm1.getId()));

        // 2. Owner updates all 10 rules to customized values
        UpdateFarmLifecycleRulesRequest updateReq = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(23)
                .hatchingAutoCompletionDays(27)
                .chickSeparationDays(38)
                .genderIdentificationDays(40)
                .pairingToEggLayingDays(4)
                .naturalHatchingEggThreshold(11)
                .brooderDays(14)
                .chickGrowthDays(125)
                .adultTransitionDays(125)
                .minimumPairingAgeDays(195)
                .feedStarterGrams(45)
                .feedGrowerGrams(80)
                .feedLayerGrams(110)
                .feedBreederGrams(130)
                .feedRoosterGrams(120)
                .build();

        mockMvc.perform(put("/api/v1/farm/lifecycle-rules")
                        .header("Authorization", "Bearer " + owner1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk());

        // 3. Verify all 10 settings immediately take effect
        assertEquals(23, lifecycleRulesService.getEggIncubationDays(farm1.getId()));
        assertEquals(27, lifecycleRulesService.getHatchingAutoCompletionDays(farm1.getId()));
        assertEquals(38, lifecycleRulesService.getChickSeparationDays(farm1.getId()));
        assertEquals(40, lifecycleRulesService.getGenderIdentificationDays(farm1.getId()));
        assertEquals(4, lifecycleRulesService.getPairingToEggLayingDays(farm1.getId()));
        assertEquals(11, lifecycleRulesService.getNaturalHatchingEggThreshold(farm1.getId()));
        assertEquals(14, lifecycleRulesService.getBrooderDays(farm1.getId()));
        assertEquals(125, lifecycleRulesService.getChickGrowthDays(farm1.getId()));
        assertEquals(125, lifecycleRulesService.getAdultTransitionDays(farm1.getId()));
        assertEquals(195, lifecycleRulesService.getMinimumPairingAgeDays(farm1.getId()));

        // 4. Verify authoritative database row matches updated values
        FarmLifecycleSetting dbSetting = settingRepository.findByFarmId(farm1.getId()).orElseThrow();
        assertEquals(23, dbSetting.getEggIncubationDays());
        assertEquals(27, dbSetting.getHatchingAutoCompletionDays());
        assertEquals(38, dbSetting.getChickSeparationDays());
        assertEquals(40, dbSetting.getGenderIdentificationDays());
        assertEquals(4, dbSetting.getPairingToEggLayingDays());
        assertEquals(11, dbSetting.getNaturalHatchingEggThreshold());
        assertEquals(14, dbSetting.getBrooderDays());
        assertEquals(125, dbSetting.getChickGrowthDays());
        assertEquals(125, dbSetting.getAdultTransitionDays());
        assertEquals(195, dbSetting.getMinimumPairingAgeDays());
        assertEquals(owner1.getEmail(), dbSetting.getUpdatedBy());
        assertNotNull(dbSetting.getUpdatedAt());
    }
}
