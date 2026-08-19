package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.ChickRegistrationDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.ChickRegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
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
class ChickRegistrationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private HatchResultRepository hatchResultRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private ChickRegistrationService chickRegistrationService;

    private Chicken farmHen213;
    private Chicken farmHen214;
    private Chicken rooster;
    private IncubatorBatch batch1;
    private IncubatorBatch batch2;

    @BeforeEach
    void setUp() {
        farmHen213 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .name("Mother Hen 213")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.of(2025, 5, 10))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        farmHen214 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000214")
                .name("Mother Hen 214")
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .breed(Breed.RHODE_ISLAND_RED)
                .origin(ChickenOrigin.PURCHASED)
                .dateOfBirth(LocalDate.of(2025, 6, 15))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        rooster = chickenRepository.save(Chicken.builder()
                .chickenCode("ROOSTER-001")
                .name("Rooster King")
                .gender(Gender.MALE)
                .category(ChickenCategory.ROOSTER)
                .breed(Breed.COUNTRY_CHICKEN)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.of(2025, 1, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        EggBatch eggBatch1 = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-213-01")
                .batchDate(LocalDate.of(2026, 1, 1))
                .sourceHen(farmHen213)
                .maleChicken(rooster)
                .totalEggs(10)
                .status(EggBatchStatus.INCUBATING)
                .build());

        batch1 = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-213-01")
                .eggBatch(eggBatch1)
                .sourceHen(farmHen213)
                .maleChicken(rooster)
                .startDate(LocalDate.of(2026, 1, 2))
                .expectedHatchDate(LocalDate.of(2026, 1, 23))
                .status(IncubatorStatus.COMPLETED)
                .build());

        hatchResultRepository.save(HatchResult.builder()
                .incubatorBatch(batch1)
                .totalEggs(10)
                .fertileEggs(10)
                .hatchedChicks(3)
                .healthyChicks(3)
                .weakChicks(0)
                .deadChicks(0)
                .deadEmbryos(0)
                .unhatchedEggs(0)
                .hatchPercentage(100.0)
                .recordedDate(LocalDate.of(2026, 1, 23))
                .build());

        EggBatch eggBatch2 = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-214-01")
                .batchDate(LocalDate.of(2026, 2, 1))
                .sourceHen(farmHen214)
                .maleChicken(rooster)
                .totalEggs(5)
                .status(EggBatchStatus.INCUBATING)
                .build());

        batch2 = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-214-01")
                .eggBatch(eggBatch2)
                .sourceHen(farmHen214)
                .maleChicken(rooster)
                .startDate(LocalDate.of(2026, 2, 2))
                .expectedHatchDate(LocalDate.of(2026, 2, 23))
                .status(IncubatorStatus.COMPLETED)
                .build());

        hatchResultRepository.save(HatchResult.builder()
                .incubatorBatch(batch2)
                .totalEggs(5)
                .fertileEggs(5)
                .hatchedChicks(2)
                .healthyChicks(2)
                .weakChicks(0)
                .deadChicks(0)
                .deadEmbryos(0)
                .unhatchedEggs(0)
                .hatchPercentage(100.0)
                .recordedDate(LocalDate.of(2026, 2, 23))
                .build());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testModule1_Mother213_FirstHatchBatch_RegistrationIDFormat() throws Exception {
        // Test Case 1, 2, 3: Mother 213, First Hatch Batch (01), Year 2026 (26)
        // 3 chicks born: 213-01-26-01, 213-01-26-02, 213-01-26-03
        mockMvc.perform(post("/chick-registration/hatch-batch/{batchId}", batch1.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.totalRegisteredChicks", is(3)))
                .andExpect(jsonPath("$.data.registeredChicks[0].chickenCode", is("213-01-26-01")))
                .andExpect(jsonPath("$.data.registeredChicks[1].chickenCode", is("213-01-26-02")))
                .andExpect(jsonPath("$.data.registeredChicks[2].chickenCode", is("213-01-26-03")));

        // Verify Adult Chicken IDs remain unchanged
        Chicken reloadedMother = chickenRepository.findById(farmHen213.getId()).orElseThrow();
        assertEquals("CHK-000213", reloadedMother.getChickenCode());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testModule1_Mother214_FirstHatchBatch_IndependentSequencing() throws Exception {
        // Test Case 6: Mother 214 first hatch: 214-01-26-01, 214-01-26-02
        mockMvc.perform(post("/chick-registration/hatch-batch/{batchId}", batch2.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.totalRegisteredChicks", is(2)))
                .andExpect(jsonPath("$.data.registeredChicks[0].chickenCode", is("214-01-26-01")))
                .andExpect(jsonPath("$.data.registeredChicks[1].chickenCode", is("214-01-26-02")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testModule1_Mother213_SecondHatchBatch_And_ChickBornLater() throws Exception {
        // First register batch 1 for mother 213 (Batch sequence 01)
        chickRegistrationService.registerChicksForHatchBatch(batch1.getId());

        // Create second hatch batch for mother 213
        EggBatch eggBatchSecond = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-213-02")
                .batchDate(LocalDate.of(2026, 3, 1))
                .sourceHen(farmHen213)
                .maleChicken(rooster)
                .totalEggs(5)
                .status(EggBatchStatus.INCUBATING)
                .build());

        IncubatorBatch batch213Second = incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-213-02")
                .eggBatch(eggBatchSecond)
                .sourceHen(farmHen213)
                .maleChicken(rooster)
                .startDate(LocalDate.of(2026, 3, 2))
                .expectedHatchDate(LocalDate.of(2026, 3, 23))
                .status(IncubatorStatus.COMPLETED)
                .build());

        // Test Case 7: Mother 213 second hatch: 2 chicks recorded at once (Input: 2) -> 213-02-26-01, 213-02-26-02
        ChickRegistrationDTOs.RegisterChicksRequest request1 = ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(farmHen213.getId())
                .incubatorBatchId(batch213Second.getId())
                .count(2)
                .hatchDate(LocalDate.of(2026, 3, 23))
                .build();

        mockMvc.perform(post("/chick-registration/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRegisteredChicks", is(2)))
                .andExpect(jsonPath("$.data.registeredChicks[0].chickenCode", is("213-02-26-01")))
                .andExpect(jsonPath("$.data.registeredChicks[1].chickenCode", is("213-02-26-02")));

        // Test Case 8: Later 1 more chick born in same batch -> 213-02-26-03
        ChickRegistrationDTOs.RegisterChicksRequest request2 = ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(farmHen213.getId())
                .incubatorBatchId(batch213Second.getId())
                .count(1)
                .hatchDate(LocalDate.of(2026, 3, 23))
                .build();

        mockMvc.perform(post("/chick-registration/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRegisteredChicks", is(1)))
                .andExpect(jsonPath("$.data.registeredChicks[0].chickenCode", is("213-02-26-03")));

        // Verify relationships preserved
        Chicken chick3 = chickenRepository.findByChickenCode("213-02-26-03").orElseThrow();
        assertEquals(farmHen213.getId(), chick3.getMotherId());
        assertEquals(LocalDate.of(2026, 3, 23), chick3.getDateOfBirth());
        assertNotNull(chick3.getCreatedAt());
    }

    @Test
    @WithMockUser(roles = "USER")
    void testGetParentChickStats() throws Exception {
        chickRegistrationService.registerChicksForHatchBatch(batch1.getId());

        mockMvc.perform(get("/chick-registration/parents/{chickenId}/stats", farmHen213.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.totalChicksProduced", is(3)))
                .andExpect(jsonPath("$.data.totalHatchBatches", is(1)));
    }
}
