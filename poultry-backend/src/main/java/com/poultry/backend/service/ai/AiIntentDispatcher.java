package com.poultry.backend.service.ai;

import java.util.List;
import java.util.Map;

public interface AiIntentDispatcher {

    /**
     * Executes authoritative queries on existing Spring Boot services and repositories based on extracted intent.
     * Returns a structured data payload map.
     */
    Map<String, Object> dispatchAndFetchData(AiIntentExtractor.ExtractedIntent intent, List<String> relatedLinks);
}
