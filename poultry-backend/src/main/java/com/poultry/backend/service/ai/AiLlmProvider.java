package com.poultry.backend.service.ai;

public interface AiLlmProvider {
    /**
     * Sends a system prompt and user message to the LLM and returns text response.
     */
    String generateContent(String systemPrompt, String userMessage);
    
    /**
     * Checks if the LLM provider API key is configured.
     */
    boolean isConfigured();
}
