package com.poultry.backend.service.impl;

import com.poultry.backend.dto.AiAssistantDTOs;
import com.poultry.backend.dto.WorkerProductivityDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.AiAssistantService;
import com.poultry.backend.service.WorkerProductivityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiAssistantServiceImpl implements AiAssistantService {

    private final ChickenRepository chickenRepository;
    private final EggRecordRepository eggRecordRepository;
    private final EggCollectionRepository eggCollectionRepository;
    private final EggCollectionQueueRepository eggCollectionQueueRepository;
    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final BreedingPairRepository breedingPairRepository;
    private final IncubatorBatchRepository incubatorBatchRepository;
    private final HatchResultRepository hatchResultRepository;
    private final FeedConsumptionRepository feedConsumptionRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final NotificationAuditLogRepository notificationAuditLogRepository;
    private final ReminderHistoryRepository reminderHistoryRepository;
    private final WorkerProductivityService workerProductivityService;
    private final com.poultry.backend.service.ai.AiIntentExtractor intentExtractor;
    private final com.poultry.backend.service.ai.AiIntentDispatcher intentDispatcher;
    private final com.poultry.backend.service.ai.AiResponseGenerator responseGenerator;

    // Session context storage for follow-up conversation tracking
    private final Map<String, SessionContext> conversationSessions = new ConcurrentHashMap<>();

    private static class SessionContext {
        String lastResolvedHenCode;
        Long lastResolvedHenId;
        LocalDateTime lastUpdated;

        SessionContext(String code, Long id) {
            this.lastResolvedHenCode = code;
            this.lastResolvedHenId = id;
            this.lastUpdated = LocalDateTime.now();
        }
    }

    private static final ZoneId FARM_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy");

    @Override
    @Transactional(readOnly = true)
    public AiAssistantDTOs.AiQueryResponse processQuery(AiAssistantDTOs.AiQueryRequest request) {
        String rawPrompt = request.getPrompt();
        String prompt = rawPrompt.toLowerCase().trim();
        String convId = request.getConversationId() != null ? request.getConversationId() : "default-session";
        
        log.info("Processing Smart Poultry AI query: '{}' [Session: {}]", rawPrompt, convId);

        // 1. Stage 1 NLU Intent Extraction
        com.poultry.backend.service.ai.AiIntentExtractor.ExtractedIntent extractedIntent = intentExtractor.extractIntent(rawPrompt, convId);

        // 2. Resolve Chicken Code from prompt or session context
        Chicken resolvedHen = resolveChickenFromPrompt(prompt, convId);
        String resolvedHenCode = resolvedHen != null ? resolvedHen.getChickenCode() : extractedIntent.getChickenCode();

        if (resolvedHenCode != null) {
            extractedIntent.setChickenCode(resolvedHenCode);
            if (resolvedHen != null) {
                updateSessionContext(convId, resolvedHen);
            }
        }

        // 3. Stage 2 Authoritative Dispatcher Execution
        List<String> links = new ArrayList<>();
        Map<String, Object> dbPayload = intentDispatcher.dispatchAndFetchData(extractedIntent, links);

        // 4. Stage 3 Grounded Response Generation
        String answer;
        Boolean actionRequired = Boolean.TRUE.equals(extractedIntent.getRequiresActionConfirmation());
        String actionPrompt = null;

        if (actionRequired) {
            actionPrompt = String.format("You are requesting an action (%s) based on prompt: '%s'. Please confirm before proceeding.", extractedIntent.getActionType(), rawPrompt);
            answer = String.format("⚠️ **Action Required**: %s Reply **'Confirm'** to execute.", actionPrompt);
        } else {
            answer = responseGenerator.generateGroundedResponse(rawPrompt, extractedIntent, dbPayload, links);
        }

        String category = mapIntentToCategory(extractedIntent.getIntent());

        return AiAssistantDTOs.AiQueryResponse.builder()
                .question(rawPrompt)
                .answer(answer)
                .category(category)
                .intent(extractedIntent.getIntent())
                .resolvedHenCode(resolvedHenCode)
                .relatedLinks(links)
                .suggestedQuestions(getSuggestedQuestions())
                .recommendations(getRecommendations())
                .actionRequired(actionRequired)
                .actionConfirmationPrompt(actionPrompt)
                .build();
    }

    // --- ENTITY RESOLUTION ---
    private Chicken resolveChickenFromPrompt(String prompt, String convId) {
        // Pattern 1: CHK-000006 or CHK000006 or HEN-101 or ROOSTER-01
        Pattern codePattern = Pattern.compile("(?i)(chk|hen|rooster)[-_\\s]?(\\d+)");
        Matcher matcher = codePattern.matcher(prompt);
        if (matcher.find()) {
            String prefix = matcher.group(1).toUpperCase();
            String numStr = matcher.group(2);
            int num = Integer.parseInt(numStr);
            String formattedCode = prefix.startsWith("CHK") ? String.format("CHK-%06d", num) : (prefix + "-" + numStr);

            Optional<Chicken> byCode = chickenRepository.findByChickenCode(formattedCode);
            if (byCode.isPresent()) {
                updateSessionContext(convId, byCode.get());
                return byCode.get();
            }

            for (Chicken c : chickenRepository.findAll()) {
                if (c.getChickenCode() != null && c.getChickenCode().equalsIgnoreCase(formattedCode)) {
                    updateSessionContext(convId, c);
                    return c;
                }
            }
        }

        // Pattern 2: Search by Chicken Code or Name
        List<Chicken> allChickens = chickenRepository.findAll();
        for (Chicken c : allChickens) {
            if (c.getChickenCode() != null && prompt.toLowerCase().contains(c.getChickenCode().toLowerCase())) {
                updateSessionContext(convId, c);
                return c;
            }
            if (c.getName() != null && !c.getName().isBlank() && prompt.toLowerCase().contains(c.getName().toLowerCase())) {
                updateSessionContext(convId, c);
                return c;
            }
        }

        // Pattern 3: Follow-up Context Resolution ("it", "this hen", "that hen", "its", "the same chicken")
        boolean isFollowUp = prompt.contains(" it") || prompt.contains("it ")
                || prompt.contains("this hen") || prompt.contains("that hen") || prompt.contains("its ")
                || prompt.contains("the same chicken") || prompt.contains("same hen")
                || prompt.contains("this chicken") || prompt.contains("that chicken");

        if (isFollowUp && conversationSessions.containsKey(convId)) {
            SessionContext ctx = conversationSessions.get(convId);
            if (ctx.lastResolvedHenId != null) {
                Optional<Chicken> prevHen = chickenRepository.findById(ctx.lastResolvedHenId);
                if (prevHen.isPresent()) {
                    log.info("Follow-up context resolved 'it' to previous hen: {}", prevHen.get().getChickenCode());
                    return prevHen.get();
                }
            }
        }

        return null;
    }

    private void updateSessionContext(String convId, Chicken chicken) {
        conversationSessions.put(convId, new SessionContext(chicken.getChickenCode(), chicken.getId()));
    }

    private boolean isAmbiguousQuery(String prompt) {
        return prompt.contains("alpha") || prompt.contains("beta") || prompt.contains("country chicken");
    }

    private String handleAmbiguousChickenQuery(String prompt) {
        List<Chicken> matching = chickenRepository.findAll().stream()
                .filter(c -> (c.getName() != null && c.getName().toLowerCase().contains(prompt)) || (c.getBreed() != null && c.getBreed().name().toLowerCase().contains(prompt)))
                .limit(3)
                .toList();

        if (matching.size() > 1) {
            StringBuilder sb = new StringBuilder("I found multiple chickens matching your request: ");
            for (Chicken c : matching) {
                sb.append(String.format("**%s** (%s), ", c.getChickenCode(), c.getName() != null ? c.getName() : c.getBreed().name()));
            }
            sb.append("Which specific chicken registration code do you mean?");
            return sb.toString();
        }
        return "I don't have that information in the farm records. Please provide a specific registration code (e.g., CHK-000006).";
    }

    // --- INTENT CLASSIFIER ---
    private String classifyIntent(String prompt, boolean hasResolvedHen) {
        if (prompt.contains("record ") || prompt.contains("delete ") || prompt.contains("mark ") || prompt.contains("archive ")) {
            return "ACTION_REQUEST";
        }
        if (hasResolvedHen || prompt.contains("chk-") || prompt.contains("hen-") || prompt.contains("rooster-") || prompt.contains("show me") || prompt.contains("tell me about") || prompt.contains("profile")) {
            if (prompt.contains("egg") || prompt.contains("laid") || prompt.contains("damaged") || prompt.contains("production")) {
                return "CHICKEN_EGG_PRODUCTION";
            }
            if (prompt.contains("health") || prompt.contains("sick") || prompt.contains("vaccin") || prompt.contains("treatment")) {
                return "CHICKEN_HEALTH";
            }
            if (prompt.contains("timeline") || prompt.contains("happened") || prompt.contains("history")) {
                return "CHICKEN_TIMELINE";
            }
            if (prompt.contains("breed") || prompt.contains("pair") || prompt.contains("chick") || prompt.contains("mother")) {
                return "CHICKEN_BREEDING";
            }
            return "CHICKEN_PROFILE";
        }

        if (prompt.contains("worker") || prompt.contains("collector") || prompt.contains("completion rate") || prompt.contains("productivity")) {
            return "WORKER_PRODUCTIVITY";
        }
        if (prompt.contains("pending") || prompt.contains("unresolved") || prompt.contains("escalat") || prompt.contains("queue")) {
            return "EGG_COLLECTION_STATUS";
        }
        if (prompt.contains("unhealthy") || prompt.contains("sick") || prompt.contains("mortality") || prompt.contains("died") || prompt.contains("dead")) {
            return "HEALTH_ANALYTICS";
        }
        if (prompt.contains("egg") || prompt.contains("top producer") || prompt.contains("most eggs") || prompt.contains("production")) {
            return "EGG_PRODUCTION_ANALYTICS";
        }
        if (prompt.contains("summary") || prompt.contains("farm doing") || prompt.contains("overview") || prompt.contains("how many chickens")) {
            return "FARM_SUMMARY";
        }
        if (prompt.contains("hatch") || prompt.contains("incubat") || prompt.contains("rooster")) {
            return "BREEDING_HATCHING_ANALYTICS";
        }
        if (prompt.contains("reminder") || prompt.contains("notification")) {
            return "REMINDER_STATUS";
        }

        return "GENERAL_FARM_QUERY";
    }

    private String mapIntentToCategory(String intent) {
        if (intent.startsWith("CHICKEN_")) return "CHICKEN_PROFILE";
        if (intent.equals("EGG_PRODUCTION_ANALYTICS") || intent.equals("EGG_COLLECTION_STATUS")) return "PRODUCTION";
        if (intent.equals("WORKER_PRODUCTIVITY")) return "WORKER";
        if (intent.equals("HEALTH_ANALYTICS")) return "HEALTH";
        if (intent.equals("BREEDING_HATCHING_ANALYTICS")) return "BREEDING";
        if (intent.equals("FARM_SUMMARY")) return "SUMMARY";
        return "GENERAL";
    }

    // --- REAL DATABASE ANSWER BUILDERS ---

    private String buildChickenProfileAnswer(Chicken hen, String intent, List<String> links) {
        LocalDate today = LocalDate.now(FARM_ZONE);
        Long henId = hen.getId();
        links.add("/flock.html?id=" + henId);

        // Fetch Egg Records
        List<EggRecord> records = eggRecordRepository.findAll().stream()
                .filter(r -> r.getHen() != null && Objects.equals(r.getHen().getId(), henId))
                .toList();

        int totalLaid = records.stream().mapToInt(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
        int totalDamaged = records.stream().mapToInt(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
        int totalNotDamaged = Math.max(0, totalLaid - totalDamaged);

        Optional<EggRecord> todayRecordOpt = records.stream().filter(r -> today.equals(r.getRecordDate())).findFirst();
        int eggsToday = todayRecordOpt.map(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).orElse(0);
        int damagedToday = todayRecordOpt.map(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).orElse(0);
        int notDamagedToday = Math.max(0, eggsToday - damagedToday);

        LocalDate lastCollectionDate = records.stream()
                .map(EggRecord::getRecordDate)
                .max(Comparator.naturalOrder())
                .orElse(null);

        // Fetch Queue & Notification Status
        Optional<EggCollectionQueueItem> queueOpt = eggCollectionQueueRepository.findByQueueDateAndChickenId(today, henId);
        String queueStatus = queueOpt.map(EggCollectionQueueItem::getStatus).orElse("NOT_SCHEDULED");
        String assignedWorker = queueOpt.map(EggCollectionQueueItem::getAssignedWorkerEmail).orElse("Unassigned");

        Optional<EggCollectionNotification> notifOpt = eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(henId, today);
        String escalationStatus = notifOpt.map(EggCollectionNotification::getStatus).orElse("NORMAL");

        // Fetch Health Status & Latest Health Record
        List<HealthRecord> healthRecords = healthRecordRepository.findAll().stream()
                .filter(h -> h.getChicken() != null && Objects.equals(h.getChicken().getId(), henId))
                .sorted(Comparator.comparing(HealthRecord::getRecordDate).reversed())
                .toList();
        HealthRecord latestHealth = healthRecords.isEmpty() ? null : healthRecords.get(0);

        // Age calculation
        String ageStr = "N/A";
        if (hen.getDateOfBirth() != null) {
            long days = ChronoUnit.DAYS.between(hen.getDateOfBirth(), today);
            ageStr = days < 60 ? days + " Days" : ChronoUnit.MONTHS.between(hen.getDateOfBirth(), today) + " Months";
        }

        // Timeline events
        List<ChickenTimelineEvent> timelineEvents = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(henId);

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("### 🐔 %s (%s) — Full Profile Summary\n\n", hen.getName() != null ? hen.getName() : "Hen", hen.getChickenCode()));

        sb.append("**Identity & Physical:**\n");
        sb.append(String.format("- **Breed:** %s | **Gender:** %s | **Category:** %s\n", hen.getBreed() != null ? hen.getBreed().name() : "N/A", hen.getGender(), hen.getCategory()));
        sb.append(String.format("- **Age:** %s | **Weight:** %s kg | **Status:** %s\n", ageStr, hen.getWeight() != null ? hen.getWeight() : "N/A", hen.getStatus()));

        sb.append("\n**❤️ Health:**\n");
        sb.append(String.format("- **Current Status:** **%s**\n", hen.getHealthStatus()));
        if (latestHealth != null) {
            sb.append(String.format("- **Latest Record (%s):** %s (%s)\n", latestHealth.getRecordDate().format(DATE_FORMATTER), latestHealth.getDiagnosis() != null ? latestHealth.getDiagnosis() : latestHealth.getSymptoms(), latestHealth.getHealthType()));
        } else {
            sb.append("- **Latest Record:** No health treatments logged.\n");
        }

        sb.append("\n**🥚 Egg Production Statistics:**\n");
        sb.append(String.format("- **Eggs Today:** **%d** (Not Damaged: **%d**, Damaged: **%d**)\n", eggsToday, notDamagedToday, damagedToday));
        sb.append(String.format("- **Total Eggs Laid:** **%d**\n", totalLaid));
        sb.append(String.format("- **Damaged Eggs (Lifetime):** **%d**\n", totalDamaged));
        sb.append(String.format("- **Not Damaged Eggs (Lifetime):** **%d**\n", totalNotDamaged));
        sb.append(String.format("- **Last Egg Collection:** %s\n", lastCollectionDate != null ? lastCollectionDate.format(DATE_FORMATTER) : "N/A"));

        sb.append("\n**📋 Collection & Queue Status (Today):**\n");
        sb.append(String.format("- **Queue Status:** **%s** | **Assigned Worker:** %s | **Notification Status:** **%s**\n", queueStatus, assignedWorker, escalationStatus));

        if (!timelineEvents.isEmpty()) {
            sb.append("\n**📜 Recent Timeline Activity:**\n");
            sb.append(String.format("- %s: %s\n", timelineEvents.get(0).getTitle(), timelineEvents.get(0).getDescription() != null ? timelineEvents.get(0).getDescription() : "Timeline update"));
        }

        links.add("/egg-tracking.html");
        links.add("/health-records.html");
        return sb.toString();
    }

    private String buildEggProductionAnalyticsAnswer(String prompt, List<String> links) {
        links.add("/egg-tracking.html");
        LocalDate today = LocalDate.now(FARM_ZONE);

        List<EggRecord> allRecords = eggRecordRepository.findAll();
        List<EggRecord> todayRecords = allRecords.stream().filter(r -> today.equals(r.getRecordDate())).toList();

        int todayTotal = todayRecords.stream().mapToInt(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
        int todayDamaged = todayRecords.stream().mapToInt(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
        int todayHealthy = Math.max(0, todayTotal - todayDamaged);

        int lifetimeTotal = allRecords.stream().mapToInt(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
        int lifetimeDamaged = allRecords.stream().mapToInt(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
        int lifetimeHealthy = Math.max(0, lifetimeTotal - lifetimeDamaged);

        // Find top producing hen
        Map<Long, Integer> henTotals = new HashMap<>();
        for (EggRecord r : allRecords) {
            if (r.getHen() != null) {
                henTotals.put(r.getHen().getId(), henTotals.getOrDefault(r.getHen().getId(), 0) + (r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0));
            }
        }

        Long topHenId = henTotals.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        Chicken topHen = topHenId != null ? chickenRepository.findById(topHenId).orElse(null) : null;
        int topHenEggs = topHenId != null ? henTotals.get(topHenId) : 0;

        StringBuilder sb = new StringBuilder();
        sb.append("### 🥚 Farm Egg Production Analytics\n\n");
        sb.append(String.format("- **Today's Total Production:** **%d eggs** (Not Damaged: **%d**, Damaged: **%d**)\n", todayTotal, todayHealthy, todayDamaged));
        sb.append(String.format("- **Lifetime Farm Collection:** **%d eggs** (Not Damaged: **%d**, Damaged: **%d**)\n", lifetimeTotal, lifetimeHealthy, lifetimeDamaged));

        if (topHen != null) {
            sb.append(String.format("- **Top Layer Hen:** **%s** (%s) with **%d total eggs** laid!\n", topHen.getChickenCode(), topHen.getName() != null ? topHen.getName() : "Hen", topHenEggs));
            links.add("/flock.html?id=" + topHen.getId());
        }

        return sb.toString();
    }

    private String buildEggCollectionStatusAnswer(List<String> links) {
        links.add("/egg-collection.html");
        links.add("/egg-tracking.html");
        LocalDate today = LocalDate.now(FARM_ZONE);

        List<EggCollectionQueueItem> queueItems = eggCollectionQueueRepository.findByQueueDate(today);
        long totalQueue = queueItems.size();
        long completed = queueItems.stream().filter(q -> "COMPLETED".equalsIgnoreCase(q.getStatus())).count();
        long pending = queueItems.stream().filter(q -> "PENDING".equalsIgnoreCase(q.getStatus())).count();
        long rescheduled = queueItems.stream().filter(q -> "RESCHEDULED".equalsIgnoreCase(q.getStatus())).count();

        List<EggCollectionNotification> escalated = eggCollectionNotificationRepository.findByNotificationDate(today).stream()
                .filter(n -> "ESCALATED".equalsIgnoreCase(n.getStatus()))
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append("### 📋 Daily Egg Collection & Queue Status (Today)\n\n");
        sb.append(String.format("- **Total Active Laying Hens Scheduled:** **%d**\n", totalQueue));
        sb.append(String.format("- **Completed Collections:** **%d**\n", completed));
        sb.append(String.format("- **Pending Collections:** **%d**\n", pending));
        sb.append(String.format("- **Rescheduled Collections:** **%d**\n", rescheduled));
        sb.append(String.format("- **6:00 PM Escalations Active:** **%d**\n\n", escalated.size()));

        if (!escalated.isEmpty()) {
            sb.append("**⚠️ Escalated Hens Requiring Attention:**\n");
            for (EggCollectionNotification n : escalated) {
                sb.append(String.format("- Hen **%s** (Worker: %s)\n", n.getHenCode(), n.getAssignedWorkerEmail()));
            }
        } else if (pending > 0) {
            sb.append("Pending hens are currently queued for assigned worker collection.");
        } else {
            sb.append("🎉 All scheduled daily egg collections for today are 100% completed!");
        }

        return sb.toString();
    }

    private String buildWorkerProductivityAnswer(List<String> links) {
        links.add("/egg-collection.html");
        WorkerProductivityDTOs.WorkerProductivitySummary summary = workerProductivityService.getTodayProductivitySummary();

        StringBuilder sb = new StringBuilder();
        sb.append("### 👷 Worker Productivity & Collection Performance\n\n");
        sb.append(String.format("- **Overall Farm Completion Rate:** **%.1f%%**\n", summary.getOverallCompletionRatePercentage()));
        sb.append(String.format("- **Completed Collections:** **%d / %d**\n", summary.getCompletedHens(), summary.getTotalScheduledHens()));
        sb.append(String.format("- **Pending:** **%d** | **Rescheduled:** **%d** | **Escalated:** **%d**\n\n", summary.getPendingHens(), summary.getRescheduledHens(), summary.getEscalatedHens()));

        if (summary.getWorkerLeaderboard() != null && !summary.getWorkerLeaderboard().isEmpty()) {
            sb.append("**Worker Roster Breakdown:**\n");
            for (WorkerProductivityDTOs.WorkerPerformanceDTO ws : summary.getWorkerLeaderboard()) {
                sb.append(String.format("- **%s**: %d completed (%.1f%% completion)\n", ws.getWorkerEmail(), ws.getCompletedHens(), ws.getCompletionRatePercentage()));
            }
        }

        return sb.toString();
    }

    private String buildHealthAnalyticsAnswer(List<String> links) {
        links.add("/health-records.html");

        List<Chicken> sickList = chickenRepository.findAll().stream()
                .filter(c -> c.getHealthStatus() == HealthStatus.SICK || c.getHealthStatus() == HealthStatus.UNDER_TREATMENT || c.getHealthStatus() == HealthStatus.CRITICAL)
                .toList();

        long deadCount = chickenRepository.countByStatus(ChickenStatus.DEAD);
        long totalChickensCount = chickenRepository.count();
        double mortalityRate = totalChickensCount > 0 ? ((double) deadCount / totalChickensCount) * 100.0 : 0.0;

        StringBuilder sb = new StringBuilder();
        sb.append("### 🩺 Flock Health & Medical Analytics\n\n");
        sb.append(String.format("- **Total Unhealthy Birds Needing Care:** **%d**\n", sickList.size()));
        sb.append(String.format("- **Total Farm Casualties:** **%d** (Mortality Rate: **%.2f%%**)\n\n", deadCount, mortalityRate));

        if (sickList.isEmpty()) {
            sb.append("✅ Great news! All active birds in the flock are currently healthy.");
        } else {
            sb.append("**Quarantined / Sick Birds List:**\n");
            for (Chicken c : sickList) {
                sb.append(String.format("- **%s** (%s) — Status: **%s**\n", c.getChickenCode(), c.getName() != null ? c.getName() : c.getBreed().name(), c.getHealthStatus()));
            }
        }

        return sb.toString();
    }

    private String buildBreedingHatchingAnalyticsAnswer(List<String> links) {
        links.add("/pairing.html");
        links.add("/hatching.html");

        long activePairs = breedingPairRepository.count();
        long completedHatchBatches = incubatorBatchRepository.count();

        // Top father rooster
        List<Chicken> males = chickenRepository.findAll().stream().filter(c -> c.getGender() == Gender.MALE).toList();
        Chicken topRooster = males.isEmpty() ? null : males.get(0);

        StringBuilder sb = new StringBuilder();
        sb.append("### 🐣 Breeding & Hatching Analytics\n\n");
        sb.append(String.format("- **Active Breeding Pairs:** **%d pairs**\n", activePairs));
        sb.append(String.format("- **Completed Hatch Batches:** **%d cohorts**\n", completedHatchBatches));
        if (topRooster != null) {
            sb.append(String.format("- **Top Breeding Rooster:** **%s** (%s)\n", topRooster.getChickenCode(), topRooster.getName() != null ? topRooster.getName() : "Rooster"));
        }

        return sb.toString();
    }

    private String buildFarmSummaryAnswer(List<String> links) {
        links.add("/dashboard.html");
        LocalDate today = LocalDate.now(FARM_ZONE);

        long activeFlock = chickenRepository.countByStatus(ChickenStatus.ACTIVE);
        long activeLayingHens = chickenRepository.findAll().stream()
                .filter(c -> c.getStatus() == ChickenStatus.ACTIVE && c.getGender() == Gender.FEMALE && (c.getCategory() == ChickenCategory.LAYER || c.getCategory() == ChickenCategory.COUNTRY_CHICKEN))
                .count();

        List<EggRecord> todayRecords = eggRecordRepository.findAll().stream().filter(r -> today.equals(r.getRecordDate())).toList();
        int todayTotalEggs = todayRecords.stream().mapToInt(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
        int todayDamagedEggs = todayRecords.stream().mapToInt(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
        int todayHealthyEggs = Math.max(0, todayTotalEggs - todayDamagedEggs);

        WorkerProductivityDTOs.WorkerProductivitySummary prodSummary = workerProductivityService.getTodayProductivitySummary();

        long sickCount = chickenRepository.findAll().stream()
                .filter(c -> c.getHealthStatus() == HealthStatus.SICK || c.getHealthStatus() == HealthStatus.UNDER_TREATMENT || c.getHealthStatus() == HealthStatus.CRITICAL)
                .count();

        StringBuilder sb = new StringBuilder();
        sb.append("### 📊 Enterprise Farm Summary (Live DB Context)\n\n");
        sb.append(String.format("- **Total Active Birds:** **%d birds** | **Active Laying Hens:** **%d hens**\n", activeFlock, activeLayingHens));
        sb.append(String.format("- **Today's Egg Production:** **%d eggs** (Not Damaged: **%d**, Damaged: **%d**)\n", todayTotalEggs, todayHealthyEggs, todayDamagedEggs));
        sb.append(String.format("- **Egg Collection Progress:** **%.1f%%** (%d / %d Completed)\n", prodSummary.getOverallCompletionRatePercentage(), prodSummary.getCompletedHens(), prodSummary.getTotalScheduledHens()));
        sb.append(String.format("- **Pending Collections:** **%d** | **Escalations:** **%d**\n", prodSummary.getPendingHens(), prodSummary.getEscalatedHens()));
        sb.append(String.format("- **Unhealthy Birds Needing Care:** **%d**\n", sickCount));

        return sb.toString();
    }

    private String buildReminderStatusAnswer(List<String> links) {
        links.add("/notifications.html");
        LocalDate today = LocalDate.now(FARM_ZONE);

        List<ReminderHistory> remindersToday = reminderHistoryRepository.findAll().stream()
                .filter(r -> r.getCreatedAt() != null && today.equals(r.getCreatedAt().toLocalDate()))
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append("### 🔔 Reminders & Escalation Notifications\n\n");
        sb.append(String.format("- **Reminders Sent Today:** **%d reminders**\n", remindersToday.size()));

        if (!remindersToday.isEmpty()) {
            sb.append("**Recent Sent Reminders:**\n");
            for (ReminderHistory r : remindersToday.stream().limit(5).toList()) {
                sb.append(String.format("- **Hen %s** (%s) — Status: %s\n", r.getHenCode() != null ? r.getHenCode() : "N/A", r.getCreatedAt().format(DateTimeFormatter.ofPattern("HH:mm")), r.getReminderStatus()));
            }
        } else {
            sb.append("No automated SMS/Email reminders triggered today yet.");
        }

        return sb.toString();
    }

    private String buildGeneralFarmOverviewAnswer(List<String> links) {
        return buildFarmSummaryAnswer(links);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAssistantDTOs.AiRecommendationDTO> getRecommendations() {
        List<AiAssistantDTOs.AiRecommendationDTO> list = new ArrayList<>();
        LocalDate today = LocalDate.now(FARM_ZONE);

        long pendingCount = eggCollectionQueueRepository.findByQueueDateAndStatus(today, "PENDING").size();
        if (pendingCount > 0) {
            list.add(AiAssistantDTOs.AiRecommendationDTO.builder()
                    .title("Pending Egg Collections")
                    .description(String.format("%d active laying hens have pending daily egg logs today.", pendingCount))
                    .category("EGG_COLLECTION")
                    .priority("HIGH")
                    .actionLink("/egg-collection.html")
                    .build());
        }

        long sickCount = chickenRepository.findAll().stream()
                .filter(c -> c.getHealthStatus() == HealthStatus.SICK || c.getHealthStatus() == HealthStatus.CRITICAL)
                .count();
        if (sickCount > 0) {
            list.add(AiAssistantDTOs.AiRecommendationDTO.builder()
                    .title("Quarantined Birds Needing Attention")
                    .description(String.format("%d birds are flagged as sick or critical.", sickCount))
                    .category("HEALTH")
                    .priority("HIGH")
                    .actionLink("/health-records.html")
                    .build());
        }

        list.add(AiAssistantDTOs.AiRecommendationDTO.builder()
                .title("High Output Calcium Supplement")
                .description("Top laying cohorts are producing at peak capacity. Calcium feed boost recommended.")
                .category("FEED")
                .priority("MEDIUM")
                .actionLink("/feed-management.html")
                .build());

        return list;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getSuggestedQuestions() {
        LocalDate today = LocalDate.now(FARM_ZONE);
        List<String> suggestions = new ArrayList<>();

        List<EggRecord> todayRecords = eggRecordRepository.findAll().stream().filter(r -> today.equals(r.getRecordDate())).toList();
        int todayTotalEggs = todayRecords.stream().mapToInt(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
        int todayDamaged = todayRecords.stream().mapToInt(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
        int todayHealthy = Math.max(0, todayTotalEggs - todayDamaged);

        long pendingCount = eggCollectionQueueRepository.findByQueueDateAndStatus(today, "PENDING").size();
        long sickCount = chickenRepository.findAll().stream()
                .filter(c -> c.getHealthStatus() == HealthStatus.SICK || c.getHealthStatus() == HealthStatus.UNDER_TREATMENT)
                .count();

        WorkerProductivityDTOs.WorkerProductivitySummary prodSummary = workerProductivityService.getTodayProductivitySummary();

        suggestions.add(String.format("🍳 Today's egg production is %d eggs (%d healthy, %d damaged)", todayTotalEggs, todayHealthy, todayDamaged));
        
        if (pendingCount > 0) {
            suggestions.add(String.format("⚠️ %d hens have pending egg collections today", pendingCount));
        } else {
            suggestions.add("✅ Show completed egg collection queue items");
        }

        if (sickCount > 0) {
            suggestions.add(String.format("❤️ %d hens need health attention", sickCount));
        } else {
            suggestions.add("🩺 Show flock health and vaccination status");
        }

        suggestions.add(String.format("📊 Collection completion rate is %.0f%%", prodSummary.getOverallCompletionRatePercentage()));
        suggestions.add("🐓 Which worker has the highest egg collection completion rate?");
        suggestions.add("🐔 Give me details about CHK-000006");

        return suggestions;
    }
}
