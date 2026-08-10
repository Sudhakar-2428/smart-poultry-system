package com.poultry.backend.service.ai.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.service.ai.AiLlmProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Slf4j
@Service
public class GeminiLlmProviderImpl implements AiLlmProvider {

    @Value("${app.ai.llm.api-key:}")
    private String apiKey;

    @Value("${app.ai.llm.model:gemini-1.5-flash}")
    private String model;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank() && !apiKey.startsWith("${");
    }

    @Override
    public String generateContent(String systemPrompt, String userMessage) {
        if (!isConfigured()) {
            log.debug("Gemini API key is not configured. Utilizing backend fallback NLU engine.");
            return null;
        }

        try {
            String url = String.format("https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s", model, apiKey);

            Map<String, Object> requestBody = new HashMap<>();
            
            // System instruction
            if (systemPrompt != null && !systemPrompt.isBlank()) {
                Map<String, Object> sysInstruction = new HashMap<>();
                sysInstruction.put("parts", List.of(Map.of("text", systemPrompt)));
                requestBody.put("system_instruction", sysInstruction);
            }

            // User prompt
            Map<String, Object> contentPart = new HashMap<>();
            contentPart.put("role", "user");
            contentPart.put("parts", List.of(Map.of("text", userMessage)));
            requestBody.put("contents", List.of(contentPart));

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                JsonNode root = objectMapper.readTree(response.getBody());
                JsonNode candidates = root.path("candidates");
                if (candidates.isArray() && candidates.size() > 0) {
                    JsonNode textNode = candidates.get(0).path("content").path("parts").get(0).path("text");
                    if (!textNode.isMissingNode()) {
                        return textNode.asText();
                    }
                }
            }
        } catch (Exception e) {
            log.error("Error communicating with Gemini LLM API: {}", e.getMessage());
        }
        return null;
    }
}
