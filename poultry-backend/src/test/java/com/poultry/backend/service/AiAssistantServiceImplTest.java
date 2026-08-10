package com.poultry.backend.service;

import com.poultry.backend.dto.AiAssistantDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class AiAssistantServiceImplTest {

    @Autowired
    private AiAssistantService aiAssistantService;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private HealthRecordRepository healthRecordRepository;

    private Chicken hen1;
    private Chicken hen2;

    @BeforeEach
    void setUp() {
        // Create test hen 1: CHK-000006
        hen1 = Chicken.builder()
                .chickenCode("CHK-000006")
                .name("Hen Alpha")
                .breed(Breed.PERUVIDAI)
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .weight(2.5)
                .build();
        hen1 = chickenRepository.save(hen1);

        // Create test hen 2: CHK-000007
        hen2 = Chicken.builder()
                .chickenCode("CHK-000007")
                .name("Hen Beta")
                .breed(Breed.SIRUVEDAI)
                .gender(Gender.FEMALE)
                .category(ChickenCategory.LAYER)
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.SICK)
                .dateOfBirth(LocalDate.now().minusMonths(8))
                .weight(2.1)
                .build();
        hen2 = chickenRepository.save(hen2);

        // Create egg record for hen 1: 5 total, 1 damaged
        EggRecord record1 = EggRecord.builder()
                .hen(hen1)
                .recordDate(LocalDate.now())
                .numberOfEggs(5)
                .damagedEggs(1)
                .remarks("Test egg log")
                .build();
        eggRecordRepository.save(record1);

        // Create health record for hen 2
        HealthRecord healthRecord = HealthRecord.builder()
                .chicken(hen2)
                .recordCode("HLT-TEST-001")
                .recordDate(LocalDate.now())
                .healthType(HealthType.DISEASE)
                .healthStatus(HealthStatus.SICK)
                .symptoms("Lethargy")
                .diagnosis("Minor cold")
                .veterinarian("Dr. Smith")
                .build();
        healthRecordRepository.save(healthRecord);
    }

    @Test
    void testQuery_HowManyChickens() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("How many chickens do I have?", "session-1", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("Active Flock Count"));
        assertTrue(response.getAnswer().contains("2"));
    }

    @Test
    void testQuery_HowManyEggsCollectedToday() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("How many eggs collected today?", "session-2", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("Today your farm has collected"));
        assertTrue(response.getAnswer().contains("5 eggs"));
        assertTrue(response.getAnswer().contains("Healthy / Not Damaged"));
        assertTrue(response.getAnswer().contains("Damaged"));
    }

    @Test
    void testQuery_HowManyEggsToday() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("How many eggs today?", "session-2b", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("Today your farm has collected"));
        assertTrue(response.getAnswer().contains("5 eggs"));
    }

    @Test
    void testQuery_HowManyDamagedEggsToday() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("How many damaged eggs today?", "session-damaged", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("1 of today's 5 eggs were damaged"));
    }

    @Test
    void testQuery_ShowSpecificChicken() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("Show me CHK-000006.", "session-3", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertEquals("CHK-000006", response.getResolvedHenCode());
        assertTrue(response.getAnswer().contains("CHK-000006"));
        assertTrue(response.getAnswer().contains("Hen Alpha"));
        assertTrue(response.getAnswer().contains("Total Eggs Laid"));
    }

    @Test
    void testQuery_FollowUpContext() {
        // Step 1: Query CHK-000006
        AiAssistantDTOs.AiQueryRequest req1 = new AiAssistantDTOs.AiQueryRequest("Give me details about CHK-000006", "session-followup", null);
        aiAssistantService.processQuery(req1);

        // Step 2: Follow-up question referring to "it"
        AiAssistantDTOs.AiQueryRequest req2 = new AiAssistantDTOs.AiQueryRequest("How many damaged eggs did it lay?", "session-followup", null);
        AiAssistantDTOs.AiQueryResponse resp2 = aiAssistantService.processQuery(req2);

        assertNotNull(resp2);
        assertEquals("CHK-000006", resp2.getResolvedHenCode());
        assertTrue(resp2.getAnswer().contains("CHK-000006"));
    }

    @Test
    void testQuery_UnhealthyChickens() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("Show unhealthy chickens", "session-4", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("CHK-000007"));
        assertTrue(response.getAnswer().contains("SICK"));
    }

    @Test
    void testQuery_UnknownChickenCode() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("Show me CHK-999999", "session-5", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("couldn't find"));
    }

    @Test
    void testQuery_OpenEggTracking() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("Open egg tracking", "session-nav", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("Opening"));
        assertTrue(response.getRelatedLinks().contains("/egg-tracking.html"));
    }

    @Test
    void testQuery_WriteActionConfirmation() {
        AiAssistantDTOs.AiQueryRequest request = new AiAssistantDTOs.AiQueryRequest("Record 2 eggs for CHK-000006", "session-write", null);
        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getActionRequired());
        assertTrue(response.getAnswer().contains("Action Required") || response.getAnswer().contains("record"));
    }
}
