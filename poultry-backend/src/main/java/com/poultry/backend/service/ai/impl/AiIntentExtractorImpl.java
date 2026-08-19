package com.poultry.backend.service.ai.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.service.ai.AiIntentExtractor;
import com.poultry.backend.service.ai.AiLlmProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiIntentExtractorImpl implements AiIntentExtractor {

    private final AiLlmProvider llmProvider;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Pattern TAMIL_SCRIPT = Pattern.compile("[\\u0B80-\\u0BFF]");
    private static final Pattern HINDI_SCRIPT = Pattern.compile("[\\u0900-\\u097F]");
    private static final Pattern NATURAL_CHICK_CODE_PATTERN = Pattern.compile("(?i)\\b(\\d+-\\d{2}-\\d{2}-\\d+)\\b");
    private static final Pattern PURCHASED_BIRD_CODE_PATTERN = Pattern.compile("(?i)\\b(\\d{4}-\\d{2}-\\d+)\\b");
    private static final Pattern CHICKEN_CODE_PATTERN = Pattern.compile("(?i)(chk|hen|rooster|chick)[-_\\s]?(\\d+)");
    private static final Pattern MOTHER_HEN_NUM_PATTERN = Pattern.compile("(?i)(?:hen|mother|mother hen)\\s+(\\d+)");

    @Override
    public ExtractedIntent extractIntent(String userPrompt, String conversationId) {
        if (userPrompt == null || userPrompt.isBlank()) {
            return ExtractedIntent.builder().intent("GET_FLOCK_SUMMARY").language("EN").confidence(0.5).build();
        }

        String prompt = userPrompt.trim();
        String detectedLanguage = detectLanguage(prompt);

        // Attempt LLM NLU extraction if API key configured
        if (llmProvider.isConfigured()) {
            try {
                String systemPrompt = """
                    You are an NLU parser for Smart Poultry System.
                    Extract intent, detected language (EN, TAMIL, TANGLISH, HINDI, HINGLISH, MIXED), chickenCode (e.g. CHK-000006, 159-02-26-01, 2026-05-159), dateRange (TODAY, YESTERDAY, THIS_WEEK, THIS_MONTH, LIFETIME), healthStatus, and targetModule.
                    Respond ONLY with valid JSON format:
                    {
                      "intent": "GET_EGG_PRODUCTION|GET_CHICKEN_FULL_PROFILE|GET_CHICKS_WITH_HEN|GET_CHICK_PROFILE|GET_CHICK_BIOLOGICAL_MOTHER|GET_CHICK_LOCATION_STATUS|GET_PURCHASED_BIRDS_COUNT|GET_PENDING_GENDER_CHICKS|GET_READY_FOR_SEPARATION_CHICKS|GET_TOP_EGG_PRODUCER|GET_PENDING_COLLECTIONS|GET_WORKER_PRODUCTIVITY|GET_SICK_CHICKENS|GET_FLOCK_SUMMARY|GET_BREEDING_ANALYTICS|GET_FEED_ANALYTICS|GET_FINANCIAL_SUMMARY|NAVIGATE_TO_MODULE|CONFIRM_WRITE_ACTION",
                      "language": "EN|TAMIL|TANGLISH|HINDI|HINGLISH|MIXED",
                      "chickenCode": "CHK-000006 or 159-02-26-01 or null",
                      "dateRange": "TODAY|YESTERDAY|THIS_WEEK|THIS_MONTH|LIFETIME",
                      "healthStatus": "SICK|CRITICAL|HEALTHY or null",
                      "confidence": 0.95
                    }
                    """;
                String jsonResponse = llmProvider.generateContent(systemPrompt, prompt);
                if (jsonResponse != null && jsonResponse.contains("{")) {
                    String cleanJson = jsonResponse.substring(jsonResponse.indexOf("{"), jsonResponse.lastIndexOf("}") + 1);
                    ExtractedIntent intent = objectMapper.readValue(cleanJson, ExtractedIntent.class);
                    if (intent != null && intent.getIntent() != null) {
                        return intent;
                    }
                }
            } catch (Exception e) {
                log.warn("LLM NLU extraction failed, falling back to rule-based parser: {}", e.getMessage());
            }
        }

        // Rule-Assisted Multilingual NLU Parser
        return parseMultilingualRules(prompt, detectedLanguage);
    }

    private String detectLanguage(String prompt) {
        if (TAMIL_SCRIPT.matcher(prompt).find()) return "TAMIL";
        if (HINDI_SCRIPT.matcher(prompt).find()) return "HINDI";
        
        String lower = prompt.toLowerCase();
        if (lower.contains("innaiku") || lower.contains("ethana") || lower.contains("potuchu") || lower.contains("kuduthuchu") || lower.contains("solllu") || lower.contains("yaru")) {
            return "TANGLISH";
        }
        if (lower.contains("aaj") || lower.contains("kitne") || lower.contains("ande") || lower.contains("diye") || lower.contains("batao")) {
            return "HINGLISH";
        }
        return "EN";
    }

    private ExtractedIntent parseMultilingualRules(String prompt, String language) {
        String lower = prompt.toLowerCase();
        String chickenCode = extractChickenCode(lower);
        String dateRange = extractDateRange(lower);

        String intent = "GET_FLOCK_SUMMARY";
        String classification = "SIMPLE_FACT";
        Boolean requiresConfirmation = false;
        String actionType = null;

        if (lower.contains("record ") || lower.contains("delete ") || lower.contains("mark ") || lower.contains("archive ")) {
            intent = "CONFIRM_WRITE_ACTION";
            classification = "WRITE_ACTION";
            requiresConfirmation = true;
            actionType = lower.contains("delete") ? "DELETE_RECORD" : lower.contains("record") ? "RECORD_EGG" : "UPDATE_STATUS";
        } else if (lower.startsWith("open ") || lower.startsWith("take me to ") || lower.contains("navigate to")) {
            intent = "NAVIGATE_TO_MODULE";
            classification = "NAVIGATION_REQUEST";
        } else if ((lower.contains("chick") || lower.contains("chicks")) && (lower.contains("with hen") || lower.contains("under hen") || lower.contains("with mother"))) {
            intent = "GET_CHICKS_WITH_HEN";
            classification = "ENTITY_DETAIL";
        } else if (lower.contains("biological mother") || (lower.contains("mother of") && chickenCode != null)) {
            intent = "GET_CHICK_BIOLOGICAL_MOTHER";
            classification = "ENTITY_DETAIL";
        } else if (lower.contains("where is chick") || (chickenCode != null && (lower.contains("where") || lower.contains("currently") || lower.contains("location")))) {
            intent = "GET_CHICK_LOCATION_STATUS";
            classification = "ENTITY_DETAIL";
        } else if (lower.contains("purchased chicken") || lower.contains("purchased bird") || lower.contains("purchased chickens") || lower.contains("purchased birds") || lower.contains("bought chicken")) {
            intent = "GET_PURCHASED_BIRDS_COUNT";
            classification = "SIMPLE_FACT";
        } else if (lower.contains("pending gender") || lower.contains("gender identification") || lower.contains("gender pending")) {
            intent = "GET_PENDING_GENDER_CHICKS";
            classification = "SIMPLE_FACT";
        } else if (lower.contains("ready for separation") || lower.contains("eligible for separation") || lower.contains("separation ready")) {
            intent = "GET_READY_FOR_SEPARATION_CHICKS";
            classification = "SIMPLE_FACT";
        } else if (chickenCode != null) {
            classification = "ENTITY_DETAIL";
            if (chickenCode.matches("^\\d+-\\d{2}-\\d{2}-\\d+$")) {
                intent = "GET_CHICK_PROFILE";
            } else if (lower.contains("egg") || lower.contains("laid") || lower.contains("damaged") || lower.contains("production")
                    || lower.contains("முட்டை") || lower.contains("potuchu") || lower.contains("kuduthuchu") || lower.contains("ande")) {
                intent = "GET_EGG_PRODUCTION";
            } else if (lower.contains("health") || lower.contains("sick") || lower.contains("vaccin") || lower.contains("சிகிச்சை") || lower.contains("beemar")) {
                intent = "GET_CHICKEN_HEALTH";
            } else {
                intent = "GET_CHICKEN_FULL_PROFILE";
            }
        } else if (lower.contains("how many damaged") || lower.contains("damaged eggs") || (lower.contains("damaged") && lower.contains("egg"))) {
            intent = "GET_DAMAGED_EGGS_TODAY";
            classification = "SIMPLE_FACT";
        } else if (lower.contains("which hen") || lower.contains("which hens") || lower.contains("produced them") || lower.contains("who laid")) {
            intent = "GET_EGG_PRODUCING_HENS_TODAY";
            classification = "ANALYTICAL_QUERY";
        } else if (lower.contains("worker") || lower.contains("collector") || lower.contains("completion rate") || lower.contains("productivity") || lower.contains("வேலை")) {
            intent = "GET_WORKER_PRODUCTIVITY";
            classification = "ANALYTICAL_QUERY";
        } else if (lower.contains("pending") || lower.contains("unresolved") || lower.contains("escalat") || lower.contains("queue") || lower.contains("பாக்கி")) {
            intent = "GET_PENDING_COLLECTIONS";
            classification = "SIMPLE_FACT";
        } else if (lower.contains("unhealthy") || lower.contains("sick") || lower.contains("mortality") || lower.contains("died") || lower.contains("dead") || lower.contains("நோயுற்ற") || lower.contains("beemar")) {
            intent = "GET_SICK_CHICKENS";
            classification = "SIMPLE_FACT";
        } else if (lower.contains("top producer") || lower.contains("most eggs") || lower.contains("highest") || lower.contains("அதிக முட்டை") || lower.contains("sabse jyada")) {
            intent = "GET_TOP_EGG_PRODUCER";
            classification = "ANALYTICAL_QUERY";
        } else if (lower.contains("egg") || lower.contains("production") || lower.contains("முட்டை") || lower.contains("ande")) {
            intent = "GET_EGG_PRODUCTION";
            classification = "SIMPLE_FACT";
        } else if (lower.contains("how many chicken") || lower.contains("how many birds") || lower.contains("flock count")) {
            intent = "GET_FLOCK_COUNT";
            classification = "SIMPLE_FACT";
        } else if (lower.contains("feed") || lower.contains("தீவனம்") || lower.contains("khana")) {
            intent = "GET_FEED_ANALYTICS";
            classification = "ANALYTICAL_QUERY";
        } else if (lower.contains("breed") || lower.contains("hatch") || lower.contains("pair") || lower.contains("குஞ்சு")) {
            intent = "GET_BREEDING_ANALYTICS";
            classification = "ANALYTICAL_QUERY";
        } else if (lower.contains("sales") || lower.contains("expense") || lower.contains("finance") || lower.contains("வருமானம்")) {
            intent = "GET_FINANCIAL_SUMMARY";
            classification = "ANALYTICAL_QUERY";
        }

        Map<String, Object> params = new HashMap<>();
        if (chickenCode != null) params.put("chickenCode", chickenCode);
        params.put("dateRange", dateRange);

        return ExtractedIntent.builder()
                .intent(intent)
                .queryClassification(classification)
                .language(language)
                .chickenCode(chickenCode)
                .dateRange(dateRange)
                .parameters(params)
                .confidence(0.92)
                .requiresActionConfirmation(requiresConfirmation)
                .actionType(actionType)
                .build();
    }

    private String extractChickenCode(String lower) {
        // 1. Natural chick code pattern: 159-02-26-01
        Matcher chickMatcher = NATURAL_CHICK_CODE_PATTERN.matcher(lower);
        if (chickMatcher.find()) {
            return chickMatcher.group(1).toUpperCase();
        }

        // 2. Purchased bird code pattern: 2026-05-159
        Matcher purchasedMatcher = PURCHASED_BIRD_CODE_PATTERN.matcher(lower);
        if (purchasedMatcher.find()) {
            return purchasedMatcher.group(1).toUpperCase();
        }

        // 3. Mother hen numeric reference: hen 159 / mother 159
        Matcher motherNumMatcher = MOTHER_HEN_NUM_PATTERN.matcher(lower);
        if (motherNumMatcher.find()) {
            return motherNumMatcher.group(1);
        }

        // 4. Standard chicken code: CHK-000006
        Matcher matcher = CHICKEN_CODE_PATTERN.matcher(lower);
        if (matcher.find()) {
            String prefix = matcher.group(1).toUpperCase();
            String numStr = matcher.group(2);
            int num = Integer.parseInt(numStr);
            return prefix.startsWith("CHK") ? String.format("CHK-%06d", num) : (prefix + "-" + numStr);
        }
        return null;
    }

    private String extractDateRange(String lower) {
        if (lower.contains("yesterday") || lower.contains("நேற்று") || lower.contains("kal")) return "YESTERDAY";
        if (lower.contains("week") || lower.contains("வாரம்") || lower.contains("hafte")) return "THIS_WEEK";
        if (lower.contains("month") || lower.contains("மாதம்") || lower.contains("mahine")) return "THIS_MONTH";
        if (lower.contains("lifetime") || lower.contains("overall") || lower.contains("மொத்தம்")) return "LIFETIME";
        return "TODAY";
    }
}
