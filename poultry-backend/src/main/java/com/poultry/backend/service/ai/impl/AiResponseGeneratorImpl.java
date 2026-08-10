package com.poultry.backend.service.ai.impl;

import com.poultry.backend.service.ai.AiIntentExtractor;
import com.poultry.backend.service.ai.AiLlmProvider;
import com.poultry.backend.service.ai.AiResponseGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiResponseGeneratorImpl implements AiResponseGenerator {

    private final AiLlmProvider llmProvider;

    @Override
    public String generateGroundedResponse(String userPrompt, AiIntentExtractor.ExtractedIntent intent, Map<String, Object> dbPayload, List<String> relatedLinks) {
        String lang = intent.getLanguage() != null ? intent.getLanguage() : "EN";

        // Attempt LLM Grounded Generation if API key is configured
        if (llmProvider.isConfigured()) {
            try {
                String systemPrompt = String.format("""
                    You are Smart Poultry Assistant answering in language '%s'.
                    STRICT RULES:
                    1. Use ONLY facts provided in the DATABASE_RESULT JSON.
                    2. NEVER invent numbers, names, egg counts, or dates.
                    3. If data is absent, state clearly that it is not available in farm records.
                    4. Respond in clean markdown formatted cards in user's language '%s'.
                    """, lang, lang);

                String userMessage = String.format("USER_QUESTION: %s\nDATABASE_RESULT: %s", userPrompt, dbPayload);
                String llmAnswer = llmProvider.generateContent(systemPrompt, userMessage);
                if (llmAnswer != null && !llmAnswer.isBlank()) {
                    return llmAnswer;
                }
            } catch (Exception e) {
                log.warn("LLM Grounded Response generation failed, using rule-based generator: {}", e.getMessage());
            }
        }

        // Authoritative Multilingual Rule Generator
        return buildMultilingualGroundedResponse(userPrompt, intent, dbPayload, lang, relatedLinks);
    }

    private String buildMultilingualGroundedResponse(String userPrompt, AiIntentExtractor.ExtractedIntent intent, Map<String, Object> data, String lang, List<String> links) {
        String intentType = intent.getIntent();
        String classification = intent.getQueryClassification() != null ? intent.getQueryClassification() : "SIMPLE_FACT";
        boolean henFound = Boolean.TRUE.equals(data.get("chickenFound"));
        String code = (String) data.get("chickenCode");

        // Explicit Module Navigation Request
        if ("NAVIGATION_REQUEST".equalsIgnoreCase(classification) || "NAVIGATE_TO_MODULE".equalsIgnoreCase(intentType)) {
            return formatNavigationResponse(userPrompt, intent, links, lang);
        }

        // Action Confirmation Prompt
        if ("WRITE_ACTION".equalsIgnoreCase(classification) || "CONFIRM_WRITE_ACTION".equalsIgnoreCase(intentType)) {
            return formatWriteActionConfirmation(userPrompt, intent, data, lang);
        }

        // Single Hen Profile Queries
        if (henFound && (intentType.equals("GET_CHICKEN_FULL_PROFILE") || intentType.equals("GET_CHICKEN_HEALTH") || (intentType.equals("GET_EGG_PRODUCTION") && code != null))) {
            return formatHenProfileResponse(data, lang, links, classification);
        }

        if (code != null && !henFound) {
            if ("TAMIL".equals(lang)) {
                return String.format("பண்ணை பதிவேடுகளில் **%s** என்ற கோழி தகவல்கள் எதுவும் இல்லை.", code);
            } else if ("TANGLISH".equals(lang)) {
                return String.format("Farm records la **%s** oda details edhum illa.", code);
            } else if ("HINDI".equals(lang) || "HINGLISH".equals(lang)) {
                return String.format("फार्म रिकॉर्ड में **%s** की जानकारी उपलब्ध नहीं है।", code);
            } else {
                return String.format("I couldn't find today's egg collection record for **%s** in the farm database.", code);
            }
        }

        // Damaged Eggs Query
        if ("GET_DAMAGED_EGGS_TODAY".equals(intentType)) {
            return formatDamagedEggsResponse(data, lang);
        }

        // Hen-wise Breakdown Query
        if ("GET_EGG_PRODUCING_HENS_TODAY".equals(intentType)) {
            return formatEggProducingHensResponse(data, lang);
        }

        // Flock Count Query
        if ("GET_FLOCK_COUNT".equals(intentType)) {
            return formatFlockCountResponse(data, lang);
        }

        // Today's Egg Production / Collection Queries
        if (intentType.equals("GET_EGG_PRODUCTION") || intentType.equals("GET_TOP_EGG_PRODUCER")) {
            return formatEggAnalyticsResponse(data, lang, links, classification);
        }

        // Worker Productivity
        if (intentType.equals("GET_WORKER_PRODUCTIVITY") || intentType.equals("GET_PENDING_COLLECTIONS")) {
            return formatWorkerProductivityResponse(data, lang, links);
        }

        // Flock Health
        if (intentType.equals("GET_SICK_CHICKENS")) {
            return formatHealthResponse(data, lang, links);
        }

        // Default Farm Overview Summary
        return formatFarmSummaryResponse(data, lang, links);
    }

    private String formatHenProfileResponse(Map<String, Object> data, String lang, List<String> links, String classification) {
        String code = (String) data.get("chickenCode");
        String name = (String) data.get("henName");
        String breed = (String) data.get("breed");
        String health = (String) data.get("healthStatus");
        int todayEggs = (int) data.getOrDefault("todayTotalEggs", 0);
        int todayDamaged = (int) data.getOrDefault("todayDamagedEggs", 0);
        int todayHealthy = (int) data.getOrDefault("todayHealthyEggs", 0);
        int lifetimeTotal = (int) data.getOrDefault("lifetimeTotalEggs", 0);
        int lifetimeDamaged = (int) data.getOrDefault("lifetimeDamagedEggs", 0);

        if ("ENTITY_DETAIL".equalsIgnoreCase(classification) || "NAVIGATION_REQUEST".equalsIgnoreCase(classification)) {
            links.add("/flock.html");
        }

        if ("TAMIL".equals(lang)) {
            return String.format("""
                ### 🐔 %s (%s) — கோழி சுயவிவரம்
                
                - **இனம்:** %s | **சுகாதார நிலை:** **%s**
                - **இன்றைய முட்டைகள்:** **%d** (நல்லது: **%d**, சேதம்: **%d**)
                - **மொத்த முட்டைகள் (வாழ்நாள்):** **%d** (சேதம்: **%d**)
                """, name, code, breed, health, todayEggs, todayHealthy, todayDamaged, lifetimeTotal, lifetimeDamaged);
        } else if ("TANGLISH".equals(lang)) {
            return String.format("""
                ### 🐔 %s (%s) — Hen Profile Summary
                
                - **Breed:** %s | **Health:** **%s**
                - **Today Eggs:** **%d** (Healthy: **%d**, Damaged: **%d**)
                - **Lifetime Total Eggs:** **%d** (Damaged: **%d**)
                """, name, code, breed, health, todayEggs, todayHealthy, todayDamaged, lifetimeTotal, lifetimeDamaged);
        } else if ("HINDI".equals(lang)) {
            return String.format("""
                ### 🐔 %s (%s) — मुर्गी विवरण
                
                - **नस्ल:** %s | **स्वास्थ्य स्थिति:** **%s**
                - **आज के अंडे:** **%d** (सही: **%d**, क्षतिग्रस्त: **%d**)
                - **कुल अंडे (आजीवन):** **%d** (क्षतिग्रस्त: **%d**)
                """, name, code, breed, health, todayEggs, todayHealthy, todayDamaged, lifetimeTotal, lifetimeDamaged);
        } else {
            return String.format("""
                ### 🐔 %s (%s) — Full Profile Summary
                
                - **Breed:** %s | **Health Status:** **%s**
                - **Eggs Today:** **%d** (Not Damaged: **%d**, Damaged: **%d**)
                - **Total Eggs Laid (Lifetime):** **%d**
                - **Damaged Eggs (Lifetime):** **%d**
                """, name, code, breed, health, todayEggs, todayHealthy, todayDamaged, lifetimeTotal, lifetimeDamaged);
        }
    }

    private String formatEggAnalyticsResponse(Map<String, Object> data, String lang, List<String> links, String classification) {
        int todayTotal = (int) data.getOrDefault("farmTodayTotalEggs", 0);
        int todayHealthy = (int) data.getOrDefault("farmTodayHealthyEggs", 0);
        int todayDamaged = (int) data.getOrDefault("farmTodayDamagedEggs", 0);
        int todayHensRecorded = (int) data.getOrDefault("todayHensRecordedCount", 0);

        if ("MODULE_DETAIL".equalsIgnoreCase(classification) || "NAVIGATION_REQUEST".equalsIgnoreCase(classification)) {
            links.add("/egg-tracking.html");
        }

        if ("TAMIL".equals(lang)) {
            return String.format("""
                🥚 **இன்றைய முட்டை சேகரிப்பு**
                
                இன்று உங்கள் பண்ணையில் **%d முட்டைகள்** சேகரிக்கப்பட்டுள்ளன.
                
                • ஆரோக்கியமானது / சேதமில்லாதது: **%d**
                • சேதமடைந்தது: **%d**
                • பதிவு செய்யப்பட்ட கோழிகள்: **%d**
                
                இந்தத் தரவு இன்றைய நேரலை முட்டை சேகரிப்பு பதிவுகளின் அடிப்படையிலானது.
                """, todayTotal, todayHealthy, todayDamaged, todayHensRecorded);
        } else if ("TANGLISH".equals(lang)) {
            return String.format("""
                🥚 **Today's Egg Collection**
                
                Innaiku unga farm la **%d eggs** collect pannirukkinga.
                
                • Healthy / Not Damaged: **%d**
                • Damaged: **%d**
                • Hens recorded: **%d**
                
                Indha data innaiku live egg records la irundhu edukkapattadhu.
                """, todayTotal, todayHealthy, todayDamaged, todayHensRecorded);
        } else if ("HINDI".equals(lang)) {
            return String.format("""
                🥚 **आज का अंडा संग्रह**
                
                आज आपके फार्म में **%d अंडे** एकत्र किए गए हैं।
                
                • स्वस्थ / बिना क्षति: **%d**
                • क्षतिग्रस्त: **%d**
                • दर्ज की गई मुर्गियां: **%d**
                
                यह डेटा आज के लाइव अंडा संग्रह रिकॉर्ड पर आधारित है।
                """, todayTotal, todayHealthy, todayDamaged, todayHensRecorded);
        } else if ("HINGLISH".equals(lang)) {
            return String.format("""
                🥚 **Today's Egg Collection**
                
                Aaj aapke farm me **%d eggs** collect hue hain.
                
                • Healthy / Not Damaged: **%d**
                • Damaged: **%d**
                • Hens recorded: **%d**
                
                Ye data aaj ke live egg collection records par aadharit hai.
                """, todayTotal, todayHealthy, todayDamaged, todayHensRecorded);
        } else {
            return String.format("""
                🥚 **Today's Egg Collection**
                
                Today your farm has collected **%d eggs**.
                
                • Healthy / Not Damaged: **%d**
                • Damaged: **%d**
                • Hens recorded: **%d**
                
                This data is based on today's egg collection records.
                """, todayTotal, todayHealthy, todayDamaged, todayHensRecorded);
        }
    }

    private String formatDamagedEggsResponse(Map<String, Object> data, String lang) {
        boolean henFound = Boolean.TRUE.equals(data.get("chickenFound"));
        int todayTotal = henFound ? (int) data.getOrDefault("todayTotalEggs", 0) : (int) data.getOrDefault("farmTodayTotalEggs", 0);
        int todayDamaged = henFound ? (int) data.getOrDefault("todayDamagedEggs", 0) : (int) data.getOrDefault("farmTodayDamagedEggs", 0);
        String code = (String) data.get("chickenCode");

        if (henFound && code != null) {
            return String.format("🥚 Hen **%s** laid %d damaged egg(s) today (out of %d total eggs).", code, todayDamaged, todayTotal);
        }
        if ("TAMIL".equals(lang)) {
            return String.format("🥚 இன்றைய %d முட்டைகளில் %d முட்டைகள் சேதமடைந்துள்ளன.", todayTotal, todayDamaged);
        } else if ("TANGLISH".equals(lang)) {
            return String.format("🥚 Innaiku collect panna %d eggs la %d eggs damaged.", todayTotal, todayDamaged);
        } else if ("HINDI".equals(lang)) {
            return String.format("🥚 आज के %d अंडों में से %d अंडे क्षतिग्रस्त थे।", todayTotal, todayDamaged);
        } else if ("HINGLISH".equals(lang)) {
            return String.format("🥚 Aaj ke %d eggs me se %d eggs damaged the.", todayTotal, todayDamaged);
        } else {
            return String.format("🥚 %d of today's %d eggs were damaged.", todayDamaged, todayTotal);
        }
    }

    private String formatEggProducingHensResponse(Map<String, Object> data, String lang) {
        int todayTotal = (int) data.getOrDefault("farmTodayTotalEggs", 0);
        @SuppressWarnings("unchecked")
        Map<String, Integer> breakdown = (Map<String, Integer>) data.get("todayHenBreakdown");

        if (breakdown == null || breakdown.isEmpty()) {
            return "No individual hen egg records logged yet for today.";
        }

        StringBuilder sb = new StringBuilder();
        if ("TAMIL".equals(lang)) {
            sb.append(String.format("🥚 **இன்றைய உற்பத்தியளித்த கோழிகள் (%d முட்டைகள்):**\n\n", todayTotal));
            for (Map.Entry<String, Integer> entry : breakdown.entrySet()) {
                sb.append(String.format("• **%s** — %d முட்டைகள்\n", entry.getKey(), entry.getValue()));
            }
        } else {
            sb.append(String.format("🥚 **Today's Hen Production Breakdown (%d eggs):**\n\n", todayTotal));
            for (Map.Entry<String, Integer> entry : breakdown.entrySet()) {
                sb.append(String.format("• **%s** — %d egg(s)\n", entry.getKey(), entry.getValue()));
            }
        }
        return sb.toString().trim();
    }

    private String formatFlockCountResponse(Map<String, Object> data, String lang) {
        long activeCount = (long) data.getOrDefault("totalActiveBirds", 0L);
        if ("TAMIL".equals(lang)) {
            return String.format("🐔 **உயிரினங்கள் எண்ணிக்கை**\n\nஉங்கள் பண்ணையில் தற்போது **%d நேரலை கோழிகள்** உள்ளன.", activeCount);
        } else if ("TANGLISH".equals(lang)) {
            return String.format("🐔 **Active Flock Count**\n\nUnga farm la ippo **%d active chickens** irukku.", activeCount);
        } else if ("HINDI".equals(lang) || "HINGLISH".equals(lang)) {
            return String.format("🐔 **सक्रिय मुर्गियों की संख्या**\n\nआपके फार्म में वर्तमान में **%d सक्रिय मुर्गियां** हैं।", activeCount);
        } else {
            return String.format("🐔 **Active Flock Count**\n\nYou currently have **%d active chickens** in your farm.", activeCount);
        }
    }

    private String formatNavigationResponse(String userPrompt, AiIntentExtractor.ExtractedIntent intent, List<String> links, String lang) {
        String lower = userPrompt.toLowerCase();
        if (lower.contains("egg")) {
            links.add("/egg-tracking.html");
            return "📂 Opening **Egg Tracking** module...";
        } else if (lower.contains("health")) {
            links.add("/health-records.html");
            return "📂 Opening **Health Records** module...";
        } else if (lower.contains("feed")) {
            links.add("/feed-management.html");
            return "📂 Opening **Feed Management** module...";
        } else if (lower.contains("sales") || lower.contains("finance")) {
            links.add("/finance.html");
            return "📂 Opening **Finance & Sales** module...";
        }
        links.add("/dashboard.html");
        return "📂 Opening Farm Dashboard...";
    }

    private String formatWriteActionConfirmation(String userPrompt, AiIntentExtractor.ExtractedIntent intent, Map<String, Object> data, String lang) {
        String code = intent.getChickenCode() != null ? intent.getChickenCode() : "the hen";
        return String.format("I can record the requested action for **%s** for today. Would you like me to save this?", code);
    }

    private String formatWorkerProductivityResponse(Map<String, Object> data, String lang, List<String> links) {
        double rate = (double) data.getOrDefault("completionRate", 0.0);
        long completed = (long) data.getOrDefault("completedHens", 0L);
        long total = (long) data.getOrDefault("totalScheduledHens", 0L);
        long pending = (long) data.getOrDefault("pendingHens", 0L);

        if ("TAMIL".equals(lang)) {
            return String.format("""
                ### 👷 தொழிலாளர் உற்பத்தித்திறன்
                
                - **சேகரிப்பு நிறைவு சதவீதம்:** **%.1f%%** (%d / %d முடிந்தது)
                - **நிலுவையில் உள்ள சேகரிப்புகள்:** **%d**
                """, rate, completed, total, pending);
        } else {
            return String.format("""
                ### 👷 Worker Productivity & Collection Performance
                
                - **Overall Farm Completion Rate:** **%.1f%%**
                - **Completed Collections:** **%d / %d**
                - **Pending Collections:** **%d**
                """, rate, completed, total, pending);
        }
    }

    private String formatHealthResponse(Map<String, Object> data, String lang, List<String> links) {
        int count = (int) data.getOrDefault("sickBirdsCount", 0);
        @SuppressWarnings("unchecked")
        List<String> sickCodes = (List<String>) data.get("sickChickenCodes");
        String codesStr = (sickCodes != null && !sickCodes.isEmpty()) ? String.join(", ", sickCodes) : "N/A";

        if (count == 0) {
            return "TAMIL".equals(lang) ? "✅ பண்ணையில் உள்ள அனைத்து கோழிகளும் ஆரோக்கியமாக உள்ளன." : "✅ All active birds in the flock are currently healthy.";
        }
        if ("TAMIL".equals(lang)) {
            return String.format("""
                ### 🩺 பண்ணை சுகாதார நிலை
                
                - **சிகிச்சை தேவைப்படும் கோழிகள் (%d):** **%s**
                """, count, codesStr);
        }
        return String.format("""
            ### 🩺 Flock Health Status
            
            - **Sick/Unhealthy Chickens (%d):** **%s** (Status: **SICK**)
            """, count, codesStr);
    }

    private String formatFarmSummaryResponse(Map<String, Object> data, String lang, List<String> links) {
        long activeCount = (long) data.getOrDefault("totalActiveBirds", 0L);
        int todayTotal = (int) data.getOrDefault("farmTodayTotalEggs", 0);
        int todayHealthy = (int) data.getOrDefault("farmTodayHealthyEggs", 0);
        int todayDamaged = (int) data.getOrDefault("farmTodayDamagedEggs", 0);
        double rate = (double) data.getOrDefault("completionRate", 0.0);

        if ("TAMIL".equals(lang)) {
            return String.format("""
                ### 📊 பண்ணை நேரலை சுருக்கம்
                
                - **மொத்த உயிரினங்கள்:** **%d கோழிகள்**
                - **இன்றைய முட்டை உற்பத்தி:** **%d முட்டைகள்** (நல்லது: **%d**, சேதம்: **%d**)
                - **சேகரிப்பு நிறைவு:** **%.1f%%**
                """, activeCount, todayTotal, todayHealthy, todayDamaged, rate);
        } else {
            return String.format("""
                ### 📊 Enterprise Farm Summary (Live DB Context)
                
                - **Total Active Birds:** **%d birds**
                - **Today's Egg Production:** **%d eggs** (Not Damaged: **%d**, Damaged: **%d**)
                - **Egg Collection Completion Rate:** **%.1f%%**
                """, activeCount, todayTotal, todayHealthy, todayDamaged, rate);
        }
    }
}
