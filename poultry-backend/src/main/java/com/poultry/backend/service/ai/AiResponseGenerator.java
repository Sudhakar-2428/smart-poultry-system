package com.poultry.backend.service.ai;

import java.util.List;
import java.util.Map;

public interface AiResponseGenerator {

    /**
     * Generates a grounded, multilingual markdown response based ONLY on retrieved database facts.
     */
    String generateGroundedResponse(String userPrompt, AiIntentExtractor.ExtractedIntent intent, Map<String, Object> dbPayload, List<String> relatedLinks);
}
