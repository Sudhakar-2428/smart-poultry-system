package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.FarmNotificationSettingsDTOs.UpdateFarmNotificationSettingsRequest;
import com.poultry.backend.dto.LifecycleRulesDTOs.UpdateFarmLifecycleRulesRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class FarmNotificationSettingsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private FarmNotificationSettingRepository notificationSettingRepository;

    @Autowired
    private BreedingPairRepository breedingPairRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private FarmLifecycleRulesService farmLifecycleRulesService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Farm farm1;
    private Farm farm2;
    private User owner1;
    private User worker1;
    private String ownerToken1;
    private String workerToken1;

    @BeforeEach
    void setUp() {
        notificationSettingRepository.deleteAll();
        farmMemberRepository.deleteAll();
        userRepository.deleteAll();
        farmRepository.deleteAll();

        farm1 = farmRepository.save(Farm.builder()
                .name("Green Pastures Farm")
                .farmUniqueId("FARM-TEST-001")
                .joinCode("JC001")
                .build());

        farm2 = farmRepository.save(Farm.builder()
                .name("Sunrise Valley Farm")
                .farmUniqueId("FARM-TEST-002")
                .joinCode("JC002")
                .build());

        owner1 = userRepository.save(User.builder()
                .email("owner1@example.com")
                .fullName("Owner One")
                .phoneNumber("9876543210")
                .password(passwordEncoder.encode("Password@123"))
                .role(Role.USER)
                .isActive(true)
                .emailVerified(true)
                .build());

        farmMemberRepository.save(FarmMember.builder()
                .farm(farm1)
                .user(owner1)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build());

        worker1 = userRepository.save(User.builder()
                .email("worker1@example.com")
                .fullName("Worker One")
                .phoneNumber("9876543211")
                .password(passwordEncoder.encode("Password@123"))
                .role(Role.USER)
                .isActive(true)
                .emailVerified(true)
                .build());

        farmMemberRepository.save(FarmMember.builder()
                .farm(farm1)
                .user(worker1)
                .role(FarmRole.WORKER)
                .status(MembershipStatus.APPROVED)
                .build());

        ownerToken1 = jwtUtils.generateToken(new CustomUserDetails(owner1));
        workerToken1 = jwtUtils.generateToken(new CustomUserDetails(worker1));
    }

    @Test
    @DisplayName("GET /api/v1/settings/notifications auto-creates and returns defaults")
    void testGetSettings_AutoCreatesDefaults() throws Exception {
        mockMvc.perform(get("/api/v1/settings/notifications")
                        .header("Authorization", "Bearer " + ownerToken1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.eggCollectionReminderTime", is("08:00")))
                .andExpect(jsonPath("$.data.missedCollectionEscalationTime", is("18:00")))
                .andExpect(jsonPath("$.data.eodEscalationTime", is("19:00")))
                .andExpect(jsonPath("$.data.notifyWorkers", is(true)))
                .andExpect(jsonPath("$.data.notifyManagers", is(true)))
                .andExpect(jsonPath("$.data.notifyPrimaryOwner", is(true)))
                .andExpect(jsonPath("$.data.theme", is("system")))
                .andExpect(jsonPath("$.data.language", is("en")));
    }

    @Test
    @DisplayName("PUT /api/v1/settings/notifications by PRIMARY_OWNER updates all configuration sections")
    void testUpdateSettings_PrimaryOwner_Success() throws Exception {
        UpdateFarmNotificationSettingsRequest request = UpdateFarmNotificationSettingsRequest.builder()
                .eggCollectionAlertsEnabled(true)
                .hatchingAlertsEnabled(true)
                .chickGrowthAlertsEnabled(true)
                .pairingBreedingAlertsEnabled(true)
                .healthAlertsEnabled(true)
                .feedAlertsEnabled(true)
                .workerPermissionAlertsEnabled(true)
                .salesPaymentAlertsEnabled(true)
                .financeInventoryAlertsEnabled(true)
                .reportsAnalyticsAlertsEnabled(true)
                .systemSecurityAlertsEnabled(true)
                .inAppChannelEnabled(true)
                .emailChannelEnabled(true)
                .smsChannelEnabled(false)
                .eggCollectionReminderTime("09:30")
                .eggCollectionSecondReminderTime("15:00")
                .missedCollectionEscalationTime("18:30")
                .eodEscalationTime("20:00")
                .quietHoursEnabled(true)
                .quietHoursStart("23:00")
                .quietHoursEnd("05:00")
                .timezone("Asia/Kolkata")
                .notifyWorkers(true)
                .notifyManagers(false)
                .notifyPrimaryOwner(true)
                .feedLowThresholdKg(60)
                .feedCriticalThresholdKg(25)
                .autoEscalateUnreadHours(12)
                .escalationLevel("PRIMARY_OWNER_ONLY")
                .theme("dark")
                .language("ta")
                .dateFormat("DD/MM/YYYY")
                .timeFormat("12h")
                .build();

        mockMvc.perform(put("/api/v1/settings/notifications")
                        .header("Authorization", "Bearer " + ownerToken1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.eggCollectionReminderTime", is("09:30")))
                .andExpect(jsonPath("$.data.eggCollectionSecondReminderTime", is("15:00")))
                .andExpect(jsonPath("$.data.missedCollectionEscalationTime", is("18:30")))
                .andExpect(jsonPath("$.data.eodEscalationTime", is("20:00")))
                .andExpect(jsonPath("$.data.notifyManagers", is(false)))
                .andExpect(jsonPath("$.data.feedLowThresholdKg", is(60)))
                .andExpect(jsonPath("$.data.feedCriticalThresholdKg", is(25)))
                .andExpect(jsonPath("$.data.theme", is("dark")))
                .andExpect(jsonPath("$.data.language", is("ta")));

        // Verify database persistence
        FarmNotificationSetting setting = notificationSettingRepository.findByFarmId(farm1.getId()).orElseThrow();
        assertEquals("09:30", setting.getEggCollectionReminderTime());
        assertEquals("dark", setting.getTheme());
        assertEquals("ta", setting.getLanguage());
    }

    @Test
    @DisplayName("PUT /api/v1/settings/notifications by WORKER returns 403 Forbidden")
    void testUpdateSettings_Worker_Forbidden() throws Exception {
        UpdateFarmNotificationSettingsRequest request = UpdateFarmNotificationSettingsRequest.builder()
                .eggCollectionReminderTime("09:30")
                .build();

        mockMvc.perform(put("/api/v1/settings/notifications")
                        .header("Authorization", "Bearer " + workerToken1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PUT /api/v1/settings/notifications with invalid time returns 400 Bad Request")
    void testUpdateSettings_InvalidTime_BadRequest() throws Exception {
        UpdateFarmNotificationSettingsRequest request = UpdateFarmNotificationSettingsRequest.builder()
                .eggCollectionReminderTime("25:99")
                .build();

        mockMvc.perform(put("/api/v1/settings/notifications")
                        .header("Authorization", "Bearer " + ownerToken1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Lifecycle Rules update dynamically recalculates active breeding pairs expectedEggLayingDate")
    void testLifecycleRecalculatesActiveBreedingPairs() {
        Chicken male = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-M-991")
                .gender(Gender.MALE)
                .category(ChickenCategory.ROOSTER)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.of(2025, 1, 1))
                .status(ChickenStatus.ACTIVE)
                .farmId(farm1.getId())
                .build());

        Chicken female = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-F-991")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.of(2025, 1, 1))
                .status(ChickenStatus.ACTIVE)
                .farmId(farm1.getId())
                .build());

        LocalDate startDate = LocalDate.of(2026, 10, 1);
        BreedingPair pair = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("PAIR-991")
                .maleChicken(male)
                .femaleChicken(female)
                .startDate(startDate)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .expectedEggLayingDate(startDate.plusDays(3))
                .status(PairStatus.ACTIVE)
                .build());

        assertEquals(LocalDate.of(2026, 10, 4), pair.getExpectedEggLayingDate());

        // Update rule: pairing to egg laying changed from 3 to 6 days
        UpdateFarmLifecycleRulesRequest updateReq = UpdateFarmLifecycleRulesRequest.builder()
                .eggIncubationDays(21)
                .hatchingAutoCompletionDays(25)
                .chickSeparationDays(35)
                .genderIdentificationDays(35)
                .pairingToEggLayingDays(6)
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

        farmLifecycleRulesService.updateRules(farm1.getId(), updateReq);

        BreedingPair updatedPair = breedingPairRepository.findById(pair.getId()).orElseThrow();
        assertEquals(LocalDate.of(2026, 10, 7), updatedPair.getExpectedEggLayingDate());
    }
}
