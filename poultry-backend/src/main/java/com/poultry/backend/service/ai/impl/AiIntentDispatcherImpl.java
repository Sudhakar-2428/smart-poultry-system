package com.poultry.backend.service.ai.impl;

import com.poultry.backend.dto.WorkerProductivityDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.WorkerProductivityService;
import com.poultry.backend.service.ai.AiIntentDispatcher;
import com.poultry.backend.service.ai.AiIntentExtractor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiIntentDispatcherImpl implements AiIntentDispatcher {

    private final ChickenRepository chickenRepository;
    private final EggRecordRepository eggRecordRepository;
    private final EggCollectionQueueRepository eggCollectionQueueRepository;
    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final BreedingPairRepository breedingPairRepository;
    private final IncubatorBatchRepository incubatorBatchRepository;
    private final FeedConsumptionRepository feedConsumptionRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final ExpenseCategoryRepository expenseCategoryRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final WorkerProductivityService workerProductivityService;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;

    private static final ZoneId FARM_ZONE = ZoneId.of("Asia/Kolkata");

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> dispatchAndFetchData(AiIntentExtractor.ExtractedIntent intent, List<String> relatedLinks) {
        Map<String, Object> data = new HashMap<>();
        String intentType = intent.getIntent();
        String chickenCode = intent.getChickenCode();
        LocalDate today = LocalDate.now(FARM_ZONE);

        log.info("Dispatching AI intent '{}' for chickenCode '{}'", intentType, chickenCode);

        // Fetch Chicken Entity if code is present
        Chicken hen = null;
        if (chickenCode != null) {
            hen = chickenRepository.findByChickenCode(chickenCode).orElse(null);
            if (hen == null) {
                // Try case-insensitive search or suffix/numeric lookup
                final String targetCode = chickenCode.trim();
                hen = chickenRepository.findAll().stream()
                        .filter(c -> c.getChickenCode() != null && (
                                c.getChickenCode().equalsIgnoreCase(targetCode) ||
                                c.getChickenCode().endsWith("-" + targetCode) ||
                                com.poultry.backend.service.impl.ChickRegistrationServiceImpl.extractMotherHenId(c).equals(targetCode) ||
                                (c.getId() != null && String.valueOf(c.getId()).equals(targetCode))
                        ))
                        .findFirst()
                        .orElse(null);
            }
        }

        data.put("chickenCode", hen != null ? hen.getChickenCode() : chickenCode);
        data.put("chickenFound", hen != null);

        if (hen != null) {
            final Long targetHenId = hen.getId();
            data.put("henId", targetHenId);
            data.put("henName", hen.getName() != null ? hen.getName() : "Hen");
            data.put("breed", hen.getBreed() != null ? hen.getBreed().name() : "N/A");
            data.put("gender", hen.getGender() != null ? hen.getGender().name() : "FEMALE");
            data.put("category", hen.getCategory() != null ? hen.getCategory().name() : "LAYER");
            data.put("origin", hen.getOrigin() != null ? hen.getOrigin().name() : "FARM_BORN");
            data.put("status", hen.getStatus() != null ? hen.getStatus().name() : "ACTIVE");
            data.put("healthStatus", hen.getHealthStatus() != null ? hen.getHealthStatus().name() : "HEALTHY");
            data.put("weight", hen.getWeight());
            relatedLinks.add("/flock.html?id=" + targetHenId);

            // Mother hen offspring queries
            List<Chicken> biologicalChicks = chickenRepository.findByMotherId(targetHenId);
            List<Chicken> activeWithMother = biologicalChicks.stream()
                    .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                    .filter(c -> "WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()) || c.getChickStatus() == null)
                    .filter(c -> c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                    .toList();

            data.put("motherHenTotalChicks", biologicalChicks.size());
            data.put("motherHenChicksCount", activeWithMother.size());
            data.put("motherHenChickCodes", activeWithMother.stream().map(Chicken::getChickenCode).toList());

            // Chick lifecycle details if the queried bird is a chick
            Chicken mother = hen.getMotherId() != null ? chickenRepository.findById(hen.getMotherId()).orElse(null) : null;
            Chicken foster = hen.getCurrentFosterHenId() != null ? chickenRepository.findById(hen.getCurrentFosterHenId()).orElse(null) : null;

            long chickAgeDays = hen.getDateOfBirth() != null ? java.time.temporal.ChronoUnit.DAYS.between(hen.getDateOfBirth(), today) : 0;
            data.put("chickAgeDays", chickAgeDays);
            data.put("motherCode", mother != null ? mother.getChickenCode() : "N/A");
            data.put("motherName", mother != null ? mother.getName() : "Unknown");
            data.put("motherOrigin", mother != null && mother.getOrigin() != null ? mother.getOrigin().name() : "N/A");
            data.put("fosterCode", foster != null ? foster.getChickenCode() : null);
            data.put("fosterName", foster != null ? foster.getName() : null);
            data.put("chickStatus", hen.getChickStatus() != null ? hen.getChickStatus() : "WITH_MOTHER");
            data.put("genderStatus", hen.getGenderStatus() != null ? hen.getGenderStatus() : (hen.getGender() != Gender.UNKNOWN ? "IDENTIFIED" : "PENDING"));
            data.put("isSeparated", "SEPARATED".equalsIgnoreCase(hen.getChickStatus()) || hen.getSeparationDate() != null);
            data.put("separationDate", hen.getSeparationDate() != null ? hen.getSeparationDate().toString() : null);
            data.put("transferDate", hen.getTransferDate() != null ? hen.getTransferDate().toString() : null);
            data.put("transferReason", hen.getTransferReason());
            int henSeparationDays = farmLifecycleRulesService.getChickSeparationDays(hen.getFarmId());
            data.put("isReadyForSeparation", chickAgeDays >= henSeparationDays && ("WITH_MOTHER".equalsIgnoreCase(hen.getChickStatus()) || hen.getChickStatus() == null));

            String locationDesc;
            if (foster != null) {
                locationDesc = "Transferred to Foster Hen " + foster.getChickenCode();
            } else if ("SEPARATED".equalsIgnoreCase(hen.getChickStatus()) || hen.getSeparationDate() != null) {
                locationDesc = "Separated from mother (In Growing Flock)";
            } else if (mother != null) {
                locationDesc = "Under Biological Mother " + mother.getChickenCode();
            } else {
                locationDesc = "In Brooder / Flock";
            }
            data.put("currentLocation", locationDesc);

            // Egg production stats for hen
            List<EggRecord> henRecords = eggRecordRepository.findAll().stream()
                    .filter(r -> r.getHen() != null && Objects.equals(r.getHen().getId(), targetHenId))
                    .toList();

            int lifetimeTotal = henRecords.stream().mapToInt(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
            int lifetimeDamaged = henRecords.stream().mapToInt(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
            int lifetimeHealthy = Math.max(0, lifetimeTotal - lifetimeDamaged);

            Optional<EggRecord> todayRecord = henRecords.stream().filter(r -> today.equals(r.getRecordDate())).findFirst();
            int todayTotal = todayRecord.map(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).orElse(0);
            int todayDamaged = todayRecord.map(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).orElse(0);
            int todayHealthy = Math.max(0, todayTotal - todayDamaged);

            data.put("lifetimeTotalEggs", lifetimeTotal);
            data.put("lifetimeDamagedEggs", lifetimeDamaged);
            data.put("lifetimeHealthyEggs", lifetimeHealthy);
            data.put("todayTotalEggs", todayTotal);
            data.put("todayDamagedEggs", todayDamaged);
            data.put("todayHealthyEggs", todayHealthy);

            // Latest health record for hen
            List<HealthRecord> healthRecords = healthRecordRepository.findAll().stream()
                    .filter(h -> h.getChicken() != null && Objects.equals(h.getChicken().getId(), targetHenId))
                    .sorted(Comparator.comparing(HealthRecord::getRecordDate).reversed())
                    .toList();
            if (!healthRecords.isEmpty()) {
                HealthRecord latest = healthRecords.get(0);
                data.put("latestDiagnosis", latest.getDiagnosis() != null ? latest.getDiagnosis() : latest.getSymptoms());
                data.put("latestTreatmentDate", latest.getRecordDate().toString());
            }

            // Timeline
            List<ChickenTimelineEvent> timeline = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(hen.getId());
            if (!timeline.isEmpty()) {
                data.put("latestTimelineTitle", timeline.get(0).getTitle());
                data.put("latestTimelineDescription", timeline.get(0).getDescription());
            }
        }

        // Global Analytics Data
        List<Chicken> allChickensList = chickenRepository.findAll();
        List<EggRecord> allRecords = eggRecordRepository.findAll();
        List<EggRecord> todayAllRecords = allRecords.stream().filter(r -> today.equals(r.getRecordDate())).toList();

        long purchasedBirdsCount = allChickensList.stream()
                .filter(c -> c.getOrigin() == ChickenOrigin.PURCHASED && c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                .count();
        long pendingGenderCount = allChickensList.stream()
                .filter(c -> ("PENDING".equalsIgnoreCase(c.getGenderStatus()) || c.getGender() == Gender.UNKNOWN) && c.getCategory() == ChickenCategory.CHICK && c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                .count();
        long readyForSeparationCount = allChickensList.stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK && ("WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()) || c.getChickStatus() == null) && c.getDateOfBirth() != null && java.time.temporal.ChronoUnit.DAYS.between(c.getDateOfBirth(), today) >= farmLifecycleRulesService.getChickSeparationDays(c.getFarmId()) && c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                .count();
        long chicksWithHenTotalCount = allChickensList.stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK && ("WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()) || c.getChickStatus() == null) && c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                .count();

        int sepDays = farmLifecycleRulesService.getChickSeparationDays(hen != null ? hen.getFarmId() : null);
        data.put("configuredSeparationDays", sepDays);
        data.put("purchasedBirdsCount", purchasedBirdsCount);
        data.put("pendingGenderCount", pendingGenderCount);
        data.put("readyForSeparationCount", readyForSeparationCount);
        data.put("chicksWithHenTotalCount", chicksWithHenTotalCount);

        int farmTodayTotal = todayAllRecords.stream().mapToInt(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
        int farmTodayDamaged = todayAllRecords.stream().mapToInt(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
        int farmTodayHealthy = Math.max(0, farmTodayTotal - farmTodayDamaged);

        data.put("farmTodayTotalEggs", farmTodayTotal);
        data.put("farmTodayDamagedEggs", farmTodayDamaged);
        data.put("farmTodayHealthyEggs", farmTodayHealthy);

        // Compute today's distinct recorded hens count and hen-wise breakdown
        Map<String, Integer> todayHenMap = new LinkedHashMap<>();
        int todayHensRecordedCount = (int) todayAllRecords.stream()
                .filter(r -> r.getHen() != null)
                .map(r -> r.getHen().getChickenCode())
                .distinct()
                .count();

        for (EggRecord r : todayAllRecords) {
            if (r.getHen() != null && r.getHen().getChickenCode() != null) {
                String code = r.getHen().getChickenCode();
                todayHenMap.put(code, todayHenMap.getOrDefault(code, 0) + (r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0));
            }
        }
        data.put("todayHensRecordedCount", todayHensRecordedCount);
        data.put("todayHenBreakdown", todayHenMap);

        // Find top producer
        Map<Long, Integer> henTotals = new HashMap<>();
        for (EggRecord r : allRecords) {
            if (r.getHen() != null) {
                henTotals.put(r.getHen().getId(), henTotals.getOrDefault(r.getHen().getId(), 0) + (r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0));
            }
        }
        Long topHenId = henTotals.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        if (topHenId != null) {
            Chicken topHen = chickenRepository.findById(topHenId).orElse(null);
            if (topHen != null) {
                data.put("topHenCode", topHen.getChickenCode());
                data.put("topHenName", topHen.getName() != null ? topHen.getName() : "Hen");
                data.put("topHenTotalEggs", henTotals.get(topHenId));
            }
        }

        // Worker Productivity Summary
        WorkerProductivityDTOs.WorkerProductivitySummary prodSummary = workerProductivityService.getTodayProductivitySummary();
        data.put("completionRate", prodSummary.getOverallCompletionRatePercentage());
        data.put("completedHens", prodSummary.getCompletedHens());
        data.put("totalScheduledHens", prodSummary.getTotalScheduledHens());
        data.put("pendingHens", prodSummary.getPendingHens());
        data.put("escalatedHens", prodSummary.getEscalatedHens());

        // Unhealthy Birds Count
        List<Chicken> sickBirds = chickenRepository.findAll().stream()
                .filter(c -> c.getHealthStatus() == HealthStatus.SICK || c.getHealthStatus() == HealthStatus.UNDER_TREATMENT || c.getHealthStatus() == HealthStatus.CRITICAL)
                .toList();
        data.put("sickBirdsCount", sickBirds.size());
        if (!sickBirds.isEmpty()) {
            List<String> sickCodes = sickBirds.stream().map(Chicken::getChickenCode).toList();
            data.put("sickChickenCodes", sickCodes);
        }

        // Active Birds Count
        data.put("totalActiveBirds", chickenRepository.countByStatus(ChickenStatus.ACTIVE));

        return data;
    }
}
