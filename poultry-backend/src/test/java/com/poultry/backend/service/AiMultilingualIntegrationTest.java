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
public class AiMultilingualIntegrationTest {

    @Autowired
    private AiAssistantService aiAssistantService;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    private Chicken hen1;

    @BeforeEach
    void setUp() {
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

        EggRecord record1 = EggRecord.builder()
                .hen(hen1)
                .recordDate(LocalDate.now())
                .numberOfEggs(4)
                .damagedEggs(1)
                .remarks("Multilingual test record")
                .build();
        eggRecordRepository.save(record1);
    }

    @Test
    void testTamilQuery() {
        AiAssistantDTOs.AiQueryRequest request = AiAssistantDTOs.AiQueryRequest.builder()
                .prompt("இன்று CHK-000006 எத்தனை முட்டை கொடுத்தது?")
                .conversationId("test-ta")
                .build();

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);
        assertNotNull(response);
        assertEquals("CHK-000006", response.getResolvedHenCode());
        assertTrue(response.getAnswer().contains("CHK-000006") || response.getAnswer().contains("முட்டை"));
    }

    @Test
    void testTanglishQuery() {
        AiAssistantDTOs.AiQueryRequest request = AiAssistantDTOs.AiQueryRequest.builder()
                .prompt("CHK-000006 innaiku ethana eggs potuchu?")
                .conversationId("test-tanglish")
                .build();

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);
        assertNotNull(response);
        assertEquals("CHK-000006", response.getResolvedHenCode());
        assertTrue(response.getAnswer().contains("CHK-000006"));
    }

    @Test
    void testHindiQuery() {
        AiAssistantDTOs.AiQueryRequest request = AiAssistantDTOs.AiQueryRequest.builder()
                .prompt("CHK-000006 ने आज कितने अंडे दिए?")
                .conversationId("test-hi")
                .build();

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);
        assertNotNull(response);
        assertEquals("CHK-000006", response.getResolvedHenCode());
        assertTrue(response.getAnswer().contains("CHK-000006"));
    }

    @Test
    void testHinglishQuery() {
        AiAssistantDTOs.AiQueryRequest request = AiAssistantDTOs.AiQueryRequest.builder()
                .prompt("CHK-000006 ne aaj kitne ande diye?")
                .conversationId("test-hinglish")
                .build();

        AiAssistantDTOs.AiQueryResponse response = aiAssistantService.processQuery(request);
        assertNotNull(response);
        assertEquals("CHK-000006", response.getResolvedHenCode());
        assertTrue(response.getAnswer().contains("CHK-000006"));
    }
}
