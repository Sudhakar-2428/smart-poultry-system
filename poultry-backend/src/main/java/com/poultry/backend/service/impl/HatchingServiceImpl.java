package com.poultry.backend.service.impl;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.mapper.HatchingMapper;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.ChickRegistrationService;
import com.poultry.backend.service.HatchingReportService;
import com.poultry.backend.service.HatchingService;
import com.poultry.backend.util.SecurityUtils;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class HatchingServiceImpl implements HatchingService {

    private final IncubatorBatchRepository incubatorBatchRepository;
    private final HatchResultRepository hatchResultRepository;
    private final BrooderBatchRepository brooderBatchRepository;
    private final EggBatchRepository eggBatchRepository;
    private final ChickenRepository chickenRepository;
    private final FarmSettingRepository farmSettingRepository;
    private final CandlingRecordRepository candlingRecordRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final HatchingReportService hatchingReportService;
    private final ChickRegistrationService chickRegistrationService;
    private final EggRecordRepository eggRecordRepository;
    private final EggItemRepository eggItemRepository;
    private final EggCollectionRepository eggCollectionRepository;
    private final BreedingPairRepository breedingPairRepository;
    private final EggCollectionQueueRepository eggCollectionQueueRepository;
    private final EggCollectionNotificationRepository eggCollectionNotificationRepository;
    private final HatchingMapper hatchingMapper;
    private final com.poultry.backend.mapper.ChickenMapper chickenMapper;
    private final com.poultry.backend.service.PoultryLifecycleService poultryLifecycleService;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;
    private final com.poultry.backend.security.FarmSecurityContext farmSecurityContext;

    @Override
    @Transactional
    public IncubatorResponse createIncubator(IncubatorRequest request) {
        log.info("Creating incubator batch. Code: {}, Egg Batch ID: {}", request.getBatchCode(), request.getEggBatchId());

        EggBatch eggBatch = eggBatchRepository.findById(request.getEggBatchId())
                .orElseThrow(() -> new NotFoundException("Egg batch not found with ID: " + request.getEggBatchId()));

        if (eggBatch.getPurpose() != null && eggBatch.getPurpose() != EggPurpose.HATCHING) {
            throw new ValidationException("Egg batch purpose must be HATCHING to create an incubator batch.");
        }
        if (eggBatch.getStatus() == EggBatchStatus.HATCHED) {
            throw new ValidationException("Egg batch status must be CREATED or BROODING to start incubation.");
        }

        String batchCode = request.getBatchCode();
        if (batchCode == null || batchCode.trim().isEmpty() || batchCode.startsWith("IB-")) {
            batchCode = "HB-2026-" + String.format("%03d", System.currentTimeMillis() % 1000);
        }

        if (incubatorBatchRepository.existsByBatchCode(batchCode)) {
            batchCode = "HB-2026-" + String.format("%03d", (System.currentTimeMillis() + 17) % 1000);
        }

        IncubatorBatch incubatorBatch = hatchingMapper.toIncubatorEntity(request);
        incubatorBatch.setBatchCode(batchCode);
        incubatorBatch.setEggBatch(eggBatch);
        incubatorBatch.setSourceHen(eggBatch.getSourceHen());
        incubatorBatch.setMaleChicken(eggBatch.getMaleChicken());
        incubatorBatch.setBreedingPair(eggBatch.getBreedingPair());
        Long farmId = eggBatch.getSourceHen() != null ? eggBatch.getSourceHen().getFarmId() : farmSecurityContext.resolveAuthorizedFarmId(null);
        int incubationDays = farmLifecycleRulesService.getEggIncubationDays(farmId);
        incubatorBatch.setExpectedHatchDate(eggBatch.getExpectedHatchDate() != null ? eggBatch.getExpectedHatchDate() : request.getStartDate().plusDays(incubationDays));

        IncubatorBatch savedBatch = incubatorBatchRepository.save(incubatorBatch);

        // Update Egg Batch status to INCUBATING
        eggBatch.setStatus(EggBatchStatus.INCUBATING);
        eggBatchRepository.save(eggBatch);

        // Record Timeline Event
        if (eggBatch.getSourceHen() != null) {
            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(eggBatch.getSourceHen())
                    .title("Incubation Started")
                    .description("Batch " + savedBatch.getBatchCode() + " started incubation with " + eggBatch.getTotalEggs() + " eggs.")
                    .eventType("INCUBATION_STARTED")
                    .createdBy("System")
                    .build();
            chickenTimelineRepository.save(event);
        }

        log.info("AUDIT: Incubation Started. Incubator Batch Code: {}, Egg Batch ID: {}",
                savedBatch.getBatchCode(), eggBatch.getId());

        return hatchingMapper.toIncubatorResponse(savedBatch);
    }

    @Override
    @Transactional(readOnly = true)
    public HatchingDashboardStats getDashboardStats() {
        List<IncubatorBatch> allBatches = incubatorBatchRepository.findAll();
        List<IncubatorBatch> activeBatches = allBatches.stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .toList();

        long activeCount = activeBatches.size();
        long eggsUnderIncubation = activeBatches.stream()
                .mapToLong(b -> b.getEggBatch() != null ? b.getEggBatch().getTotalEggs() : 0)
                .sum();

        LocalDate today = LocalDate.now();
        long expectedToday = activeBatches.stream()
                .filter(b -> b.getExpectedHatchDate() != null && b.getExpectedHatchDate().equals(today))
                .count();

        List<HatchResult> results = hatchResultRepository.findAll();
        long totalHatched = results.stream().mapToLong(r -> r.getHatchedChicks() != null ? r.getHatchedChicks() : 0).sum();
        long totalFailed = results.stream().mapToLong(r -> (r.getDeadEmbryos() != null ? r.getDeadEmbryos() : 0) + (r.getUnhatchedEggs() != null ? r.getUnhatchedEggs() : 0)).sum();

        double avgSuccessRate = 0.0;
        if (!results.isEmpty()) {
            avgSuccessRate = results.stream().mapToDouble(r -> r.getHatchPercentage() != null ? r.getHatchPercentage() : 0.0).average().orElse(0.0);
        }

        return HatchingDashboardStats.builder()
                .activeHatchBatches(activeCount)
                .eggsUnderIncubation(eggsUnderIncubation)
                .expectedHatchToday(expectedToday)
                .successfullyHatched(totalHatched)
                .failedEggs(totalFailed)
                .hatchSuccessRate(avgSuccessRate)
                .build();
    }

    @Override
    @Transactional
    public CandlingRecordDTOs.CandlingRecordResponse recordCandling(CandlingRecordDTOs.CandlingRecordRequest request) {
        IncubatorBatch batch = incubatorBatchRepository.findById(request.getIncubatorBatchId())
                .orElseThrow(() -> new NotFoundException("Incubator batch not found with ID: " + request.getIncubatorBatchId()));

        CandlingRecord record = CandlingRecord.builder()
                .incubatorBatch(batch)
                .candlingDate(request.getCandlingDate())
                .candlingDay(request.getCandlingDay())
                .fertileEggs(request.getFertileEggs())
                .infertileEggs(request.getInfertileEggs())
                .deadEmbryos(request.getDeadEmbryos())
                .remarks(request.getRemarks())
                .build();

        CandlingRecord saved = candlingRecordRepository.save(record);

        // Record Timeline Event
        if (batch.getSourceHen() != null) {
            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(batch.getSourceHen())
                    .title("Candling Recorded - Day " + request.getCandlingDay())
                    .description("Candling check for " + batch.getBatchCode() + ": " + request.getFertileEggs() + " fertile, " + request.getInfertileEggs() + " infertile, " + request.getDeadEmbryos() + " dead embryos.")
                    .eventType("CANDLING_CHECK")
                    .createdBy("System")
                    .build();
            chickenTimelineRepository.save(event);
        }

        return hatchingMapper.toCandlingResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CandlingRecordDTOs.CandlingRecordResponse> getCandlingRecords(Long batchId) {
        return candlingRecordRepository.findByIncubatorBatchIdOrderByCandlingDayAsc(batchId).stream()
                .map(hatchingMapper::toCandlingResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public IncubatorResponse getIncubatorById(Long id) {
        log.info("Fetching incubator details for ID: {}", id);
        IncubatorBatch batch = incubatorBatchRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Incubator batch not found with ID: " + id));
        return buildNaturalHatchingResponse(batch);
    }

    @Override
    @Transactional
    public IncubatorResponse updateIncubator(Long id, IncubatorRequest request) {
        log.info("Updating incubator batch ID: {}", id);

        IncubatorBatch batch = incubatorBatchRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Incubator batch not found with ID: " + id));

        if (!batch.getBatchCode().equalsIgnoreCase(request.getBatchCode())) {
            if (incubatorBatchRepository.existsByBatchCode(request.getBatchCode())) {
                throw new DuplicateRecordException("Incubator batch code '" + request.getBatchCode() + "' is already registered.");
            }
        }

        EggBatch eggBatch = eggBatchRepository.findById(request.getEggBatchId())
                .orElseThrow(() -> new NotFoundException("Egg batch not found with ID: " + request.getEggBatchId()));

        batch.setBatchCode(request.getBatchCode());
        batch.setEggBatch(eggBatch);
        batch.setStartDate(request.getStartDate());
        batch.setStatus(request.getStatus());
        batch.setTemperature(request.getTemperature());
        batch.setHumidity(request.getHumidity());
        batch.setNotes(request.getNotes());

        IncubatorBatch updated = incubatorBatchRepository.save(batch);
        return hatchingMapper.toIncubatorResponse(updated);
    }

    @Override
    @Transactional
    public IncubatorResponse changeIncubatorStatus(Long id, IncubatorStatusRequest request) {
        log.info("Changing incubator status for ID: {} to {}", id, request.getStatus());

        IncubatorBatch batch = incubatorBatchRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Incubator batch not found with ID: " + id));

        batch.setStatus(request.getStatus());
        if (request.getActualHatchDate() != null) {
            batch.setActualHatchDate(request.getActualHatchDate());
        }

        IncubatorBatch updated = incubatorBatchRepository.save(batch);
        return hatchingMapper.toIncubatorResponse(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<IncubatorResponse> searchIncubators(
            String batchCode,
            IncubatorStatus status,
            LocalDate expectedHatchDate,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        Specification<IncubatorBatch> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (batchCode != null && !batchCode.trim().isEmpty()) {
                predicates.add(cb.like(cb.lower(root.get("batchCode")), "%" + batchCode.toLowerCase().trim() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (expectedHatchDate != null) {
                predicates.add(cb.equal(root.get("expectedHatchDate"), expectedHatchDate));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startDate"), endDate));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return incubatorBatchRepository.findAll(spec, pageable).map(hatchingMapper::toIncubatorResponse);
    }

    @Override
    @Transactional
    public HatchResultResponse saveHatchResult(HatchResultRequest request) {
        log.info("Saving hatch result for incubator ID: {}", request.getIncubatorBatchId());

        IncubatorBatch batch = incubatorBatchRepository.findById(request.getIncubatorBatchId())
                .orElseThrow(() -> new NotFoundException("Incubator batch not found with ID: " + request.getIncubatorBatchId()));

        int totalEggs = batch.getEggBatch() != null ? batch.getEggBatch().getTotalEggs() : 0;

        // Perform validations
        if (request.getFertileEggs() > totalEggs) {
            throw new ValidationException("Cannot record fertile eggs greater than total eggs.");
        }
        if (request.getHatchedChicks() > request.getFertileEggs()) {
            throw new ValidationException("Cannot hatch more chicks than fertile eggs.");
        }
        if (request.getDeadEmbryos() != null && request.getDeadEmbryos() > request.getFertileEggs()) {
            throw new ValidationException("Cannot record dead embryos greater than fertile eggs.");
        }

        int unhatchedEggs = Math.max(0, totalEggs - request.getHatchedChicks());

        double hatchPercentage = totalEggs > 0
                ? ((double) request.getHatchedChicks() / totalEggs) * 100.0
                : 0.0;

        HatchResult result = hatchingMapper.toHatchEntity(request);
        result.setIncubatorBatch(batch);
        result.setTotalEggs(totalEggs);
        result.setUnhatchedEggs(unhatchedEggs);
        result.setHatchPercentage(hatchPercentage);

        HatchResult savedHatchResult = hatchResultRepository.save(result);

        // Update incubator status to COMPLETED and set actual hatch date
        batch.setStatus(IncubatorStatus.COMPLETED);
        batch.setActualHatchDate(request.getRecordedDate());
        incubatorBatchRepository.save(batch);

        // Update underlying EggBatch status to HATCHED
        if (batch.getEggBatch() != null) {
            EggBatch eggBatch = batch.getEggBatch();
            eggBatch.setStatus(EggBatchStatus.HATCHED);
            eggBatch.setActualHatchDate(request.getRecordedDate());
            eggBatchRepository.save(eggBatch);
        }

        // Timeline event: Hatching Completed
        if (batch.getSourceHen() != null) {
            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(batch.getSourceHen())
                    .title("Hatching Completed")
                    .description("Hatching completed for batch " + batch.getBatchCode() + ". Hatched: " + savedHatchResult.getHatchedChicks() + "/" + totalEggs + " (" + String.format("%.1f", hatchPercentage) + "%).")
                    .eventType("HATCHING_COMPLETED")
                    .createdBy("System")
                    .build();
            chickenTimelineRepository.save(event);
        }

        log.info("AUDIT: Hatch Completed. Incubator Batch Code: {}, Hatched Chicks: {}, Hatch %: {}",
                batch.getBatchCode(), savedHatchResult.getHatchedChicks(), savedHatchResult.getHatchPercentage());

        // Automatically generate Hatching Report
        try {
            hatchingReportService.generateHatchingReport(batch.getId());
            log.info("AUDIT: Automatic Hatching Report generated for batch: {}", batch.getBatchCode());
        } catch (Exception e) {
            log.error("Failed to auto-generate hatching report for batch: {}", batch.getBatchCode(), e);
        }

        // Automatically register healthy chicks
        try {
            chickRegistrationService.registerChicksForHatchBatch(batch.getId());
            log.info("AUDIT: Automatic Chick Registration completed for batch: {}", batch.getBatchCode());
        } catch (Exception e) {
            log.error("Failed to auto-register chicks for batch: {}", batch.getBatchCode(), e);
        }

        return hatchingMapper.toHatchResponse(savedHatchResult);
    }

    @Override
    @Transactional(readOnly = true)
    public HatchResultResponse getHatchResultById(Long id) {
        log.info("Retrieving hatch result details for ID: {}", id);
        HatchResult result = hatchResultRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Hatch result not found with ID: " + id));
        return hatchingMapper.toHatchResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<HatchResultResponse> searchHatchResults(
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        log.info("Searching hatch results inside given time frame");

        Specification<HatchResult> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("recordedDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("recordedDate"), endDate));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return hatchResultRepository.findAll(spec, pageable).map(hatchingMapper::toHatchResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BrooderResponse> searchBrooders(
            String brooderCode,
            BrooderStatus status,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        log.info("Searching brooder cohorts with filters");

        Specification<BrooderBatch> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (brooderCode != null && !brooderCode.trim().isEmpty()) {
                predicates.add(cb.like(cb.lower(root.get("brooderCode")), "%" + brooderCode.toLowerCase().trim() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startDate"), endDate));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return brooderBatchRepository.findAll(spec, pageable).map(hatchingMapper::toBrooderResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public BrooderResponse getBrooderById(Long id) {
        log.info("Fetching brooder cohort details for ID: {}", id);
        BrooderBatch batch = brooderBatchRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Brooder batch not found with ID: " + id));
        return hatchingMapper.toBrooderResponse(batch);
    }

    @Override
    @Transactional
    public BrooderResponse completeBrooder(Long id) {
        log.info("Completing brooder cohort ID: {}", id);

        BrooderBatch batch = brooderBatchRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Brooder batch not found with ID: " + id));

        BrooderStatus oldStatus = batch.getStatus();
        batch.setStatus(BrooderStatus.COMPLETED);
        batch.setActualEndDate(LocalDate.now());

        BrooderBatch updated = brooderBatchRepository.save(batch);
        log.info("AUDIT: Brooder Status Change. ID: {}, status changed from {} to {}", id, oldStatus, updated.getStatus());

        if (batch.getHatchResult() != null) {
            List<Chicken> chicks = chickenRepository.findByHatchResultId(batch.getHatchResult().getId());
            for (Chicken chick : chicks) {
                if (chick.getStatus() == ChickenStatus.BROODER) {
                    chick.setStatus(ChickenStatus.GROWING);
                    chickenRepository.save(chick);
                    log.info("AUDIT: Chick status updated from BROODER to GROWING. Chicken ID: {}", chick.getId());
                }
            }
        }

        return hatchingMapper.toBrooderResponse(updated);
    }

    // ============================================================
    // MODULE 2 — TRADITIONAL NATURAL HATCHING LIFECYCLE METHODS
    // ============================================================

    private static final java.time.ZoneId IST_ZONE = java.time.ZoneId.of("Asia/Kolkata");

    @Override
    @Transactional
    public ChickRegistrationDTOs.ChickRegistrationSummaryResponse recordChicksBorn(Long batchId, NaturalHatchingDTOs.RecordChicksBornRequest request) {
        log.info("Recording {} chicks born for incubator/hatch batch ID: {}", request != null ? request.getCount() : 0, batchId);

        if (request == null || request.getCount() == null || request.getCount() <= 0) {
            throw new ValidationException("Count of chicks born must be greater than 0");
        }

        IncubatorBatch batch = incubatorBatchRepository.findById(batchId)
                .orElseThrow(() -> new NotFoundException("Hatching batch not found with ID: " + batchId));

        if (batch.getStatus() == IncubatorStatus.COMPLETED || batch.getStatus() == IncubatorStatus.CANCELLED) {
            throw new ValidationException("Cannot record chicks for a hatch batch that is already " + batch.getStatus());
        }

        // Validate Day 18 incubation rule
        LocalDate startDate = batch.getStartDate() != null ? batch.getStartDate() : LocalDate.now(IST_ZONE);
        long daysPassed = java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now(IST_ZONE)) + 1;
        int currentDay = (int) Math.max(1, daysPassed);
        if (currentDay < 18) {
            throw new ValidationException("Record Chicks Born is available starting from Day 18 of incubation (current incubation day: Day " + currentDay + ").");
        }

        // Validate max chicks limit vs eggs kept
        Long hatchFarmId = batch.getSourceHen() != null ? batch.getSourceHen().getFarmId() : (batch.getBroodyHen() != null ? batch.getBroodyHen().getFarmId() : null);
        int defaultThreshold = farmLifecycleRulesService.getNaturalHatchingEggThreshold(hatchFarmId);
        int eggsKept = batch.getEggsKeptForHatching() != null ? batch.getEggsKeptForHatching() : (batch.getEggBatch() != null && batch.getEggBatch().getTotalEggs() != null ? batch.getEggBatch().getTotalEggs() : defaultThreshold);
        
        IncubatorResponse currentStatus = buildNaturalHatchingResponse(batch);
        long existingChicks = currentStatus.getChicksBornCount() != null ? currentStatus.getChicksBornCount() : 0;
        long remainingEggs = eggsKept - existingChicks;

        if (existingChicks + request.getCount() > eggsKept) {
            if (remainingEggs <= 0) {
                throw new ValidationException("Cannot record " + request.getCount() + " chicks. All " + eggsKept + " eggs have already been recorded.");
            } else {
                throw new ValidationException("Cannot record " + request.getCount() + " chicks. Only " + remainingEggs + " egg" + (remainingEggs == 1 ? " remains" : "s remain") + " unrecorded.");
            }
        }

        Chicken mother = batch.getSourceHen() != null ? batch.getSourceHen() : (batch.getEggBatch() != null ? batch.getEggBatch().getSourceHen() : null);
        if (mother == null && batch.getBroodyHen() != null) {
            mother = batch.getBroodyHen();
        }

        if (mother == null) {
            throw new ValidationException("Mother hen is required to record born chicks for hatch batch " + batch.getBatchCode());
        }

        LocalDate hatchDate = request.getHatchDate() != null ? request.getHatchDate() : LocalDate.now(IST_ZONE);

        // Create or update HatchResult to link chicks to this incubator batch
        java.util.Optional<HatchResult> hatchResultOpt = hatchResultRepository.findByIncubatorBatchId(batchId);
        HatchResult hatchResult;
        if (hatchResultOpt.isPresent()) {
            hatchResult = hatchResultOpt.get();
            hatchResult.setHatchedChicks((hatchResult.getHatchedChicks() != null ? hatchResult.getHatchedChicks() : 0) + request.getCount());
            hatchResult.setHealthyChicks((hatchResult.getHealthyChicks() != null ? hatchResult.getHealthyChicks() : 0) + request.getCount());
            hatchResultRepository.save(hatchResult);
        } else {
            hatchResult = HatchResult.builder()
                    .incubatorBatch(batch)
                    .totalEggs(eggsKept)
                    .fertileEggs(request.getCount())
                    .hatchedChicks(request.getCount())
                    .healthyChicks(request.getCount())
                    .weakChicks(0)
                    .deadChicks(0)
                    .deadEmbryos(0)
                    .unhatchedEggs(Math.max(0, eggsKept - request.getCount()))
                    .hatchPercentage(eggsKept > 0 ? (request.getCount() / (double)eggsKept) * 100 : 0.0)
                    .recordedDate(LocalDate.now(IST_ZONE))
                    .remarks("Partial hatch result recorded during natural hatching")
                    .build();
            hatchResultRepository.save(hatchResult);
        }

        ChickRegistrationDTOs.RegisterChicksRequest regRequest = ChickRegistrationDTOs.RegisterChicksRequest.builder()
                .motherId(mother.getId())
                .incubatorBatchId(batch.getId())
                .eggBatchId(batch.getEggBatch() != null ? batch.getEggBatch().getId() : null)
                .count(request.getCount())
                .hatchDate(hatchDate)
                .remarks(request.getNotes() != null ? request.getNotes() : "Recorded chicks born for batch " + batch.getBatchCode())
                .build();

        ChickRegistrationDTOs.ChickRegistrationSummaryResponse summary = chickRegistrationService.registerChicks(regRequest);

        // Keep batch ACTIVE (Partial Hatching rule)
        log.info("Successfully recorded {} chicks for batch {}. Hatch batch remains ACTIVE.", request.getCount(), batch.getBatchCode());
        return summary;
    }

    @Override
    @Transactional
    public IncubatorResponse markHenLeft(Long batchId, NaturalHatchingDTOs.MarkHenLeftRequest request, String currentUser) {
        IncubatorBatch batch = incubatorBatchRepository.findById(batchId)
                .orElseThrow(() -> new NotFoundException("Hatching batch not found with ID: " + batchId));

        if (batch.getStatus() == IncubatorStatus.COMPLETED || batch.getStatus() == IncubatorStatus.CANCELLED) {
            throw new ValidationException("Cannot mark hen left for a batch that is already " + batch.getStatus());
        }

        if (batch.getHenLeftAt() != null) {
            throw new ValidationException("Hen left nest event has already been recorded for batch " + batch.getBatchCode());
        }

        LocalDateTime now = LocalDateTime.now(IST_ZONE);
        batch.setHenLeftAt(now);
        batch.setHenLeftDate(now.toLocalDate());
        batch.setHenLeftRecordedBy(currentUser != null ? currentUser : "System");
        if (request != null && request.getNotes() != null && !request.getNotes().isEmpty()) {
            String updatedNotes = (batch.getNotes() != null ? batch.getNotes() + "\n" : "") + "[HEN LEFT NEST]: " + request.getNotes();
            batch.setNotes(updatedNotes);
        }

        // IMPORTANT: Hen Left does NOT automatically complete the hatch! Batch remains ACTIVE until manually completed or Day 25.
        IncubatorBatch updated = incubatorBatchRepository.save(batch);

        if (batch.getSourceHen() != null) {
            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(batch.getSourceHen())
                    .title("Hen Left Nest")
                    .description("Hen temporarily or permanently left nest for Hatch Batch " + batch.getBatchCode() + ".")
                    .eventType("HEN_LEFT_NEST")
                    .createdBy(currentUser != null ? currentUser : "System")
                    .build();
            chickenTimelineRepository.save(event);
        }

        return buildNaturalHatchingResponse(updated);
    }

    @Override
    @Transactional
    public IncubatorResponse completeHatching(Long batchId, NaturalHatchingDTOs.CompleteHatchingRequest request, String currentUser) {
        log.info("Manually completing hatch batch ID: {}", batchId);

        IncubatorBatch batch = incubatorBatchRepository.findById(batchId)
                .orElseThrow(() -> new NotFoundException("Hatching batch not found with ID: " + batchId));

        LocalDateTime now = LocalDateTime.now(IST_ZONE);
        batch.setStatus(IncubatorStatus.COMPLETED);
        batch.setCompletedDate(now.toLocalDate());
        batch.setCompletedTime(now);
        batch.setCompletionReason(request != null && request.getReason() != null && !request.getReason().isEmpty()
                ? request.getReason()
                : "Manually completed by worker");
        batch.setCompletedBy(currentUser != null ? currentUser : "System");
        batch.setActualHatchDate(now.toLocalDate());

        IncubatorBatch updated = incubatorBatchRepository.save(batch);

        if (batch.getEggBatch() != null) {
            EggBatch eggBatch = batch.getEggBatch();
            eggBatch.setStatus(EggBatchStatus.HATCHED);
            eggBatch.setActualHatchDate(now.toLocalDate());
            eggBatchRepository.save(eggBatch);
        }

        Chicken broodyHen = batch.getBroodyHen() != null ? batch.getBroodyHen() : batch.getSourceHen();
        if (broodyHen != null) {
            if (broodyHen.getStatus() == ChickenStatus.BROODER) {
                broodyHen.setStatus(ChickenStatus.ACTIVE);
                chickenRepository.save(broodyHen);
            }
            poultryLifecycleService.syncHenLifecycleStage(broodyHen.getId());
        }

        return buildNaturalHatchingResponse(updated);
    }

    @Override
    @Transactional
    public void checkAndAutoCompleteOverdueBatches() {
        LocalDate todayInIst = LocalDate.now(IST_ZONE);
        List<IncubatorBatch> activeBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .toList();

        for (IncubatorBatch batch : activeBatches) {
            if (batch.getStartDate() != null) {
                long daysPassed = ChronoUnit.DAYS.between(batch.getStartDate(), todayInIst) + 1;
                int currentDay = (int) Math.max(1, daysPassed);

                Long batchFarmId = batch.getBroodyHen() != null ? batch.getBroodyHen().getFarmId() :
                        (batch.getSourceHen() != null ? batch.getSourceHen().getFarmId() : null);
                int autoCompletionDays = farmLifecycleRulesService.getHatchingAutoCompletionDays(batchFarmId);

                if (currentDay >= autoCompletionDays) {
                    log.info("Auto-completion threshold {} days reached for hatch batch {}. Automatically completing lifecycle...", autoCompletionDays, batch.getBatchCode());
                    batch.setStatus(IncubatorStatus.COMPLETED);
                    batch.setCompletedDate(todayInIst);
                    batch.setCompletedTime(LocalDateTime.now(IST_ZONE));
                    batch.setCompletionReason("Maximum " + autoCompletionDays + "-day natural hatching period reached.");
                    batch.setCompletedBy("System Auto-Completion");
                    batch.setActualHatchDate(todayInIst);
                    incubatorBatchRepository.save(batch);

                    if (batch.getEggBatch() != null) {
                        EggBatch eggBatch = batch.getEggBatch();
                        eggBatch.setStatus(EggBatchStatus.HATCHED);
                        eggBatch.setActualHatchDate(todayInIst);
                        eggBatchRepository.save(eggBatch);
                    }

                    Chicken broodyHen = batch.getBroodyHen() != null ? batch.getBroodyHen() : batch.getSourceHen();
                    if (broodyHen != null) {
                        if (broodyHen.getStatus() == ChickenStatus.BROODER) {
                            broodyHen.setStatus(ChickenStatus.ACTIVE);
                            chickenRepository.save(broodyHen);
                        }
                        poultryLifecycleService.syncHenLifecycleStage(broodyHen.getId());
                    }
                }
            }
        }
    }

    @Override
    @Transactional
    public List<IncubatorResponse> getActiveNaturalHatches() {
        log.info("Fetching all active natural brooding batches");
        checkAndAutoCompleteOverdueBatches();

        List<IncubatorBatch> batches = incubatorBatchRepository.findAll();
        List<IncubatorResponse> activeResponses = new ArrayList<>();

        for (IncubatorBatch batch : batches) {
            if (batch.getStatus() == IncubatorStatus.ACTIVE) {
                activeResponses.add(buildNaturalHatchingResponse(batch));
            }
        }

        return activeResponses;
    }

    @Override
    @Transactional(readOnly = true)
    public List<IncubatorResponse> getHatchingHistory() {
        log.info("Fetching natural hatching history...");
        return incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.COMPLETED || b.getStatus() == IncubatorStatus.CANCELLED)
                .map(this::buildNaturalHatchingResponse)
                .toList();
    }

    private IncubatorResponse buildNaturalHatchingResponse(IncubatorBatch batch) {
        IncubatorResponse response = hatchingMapper.toIncubatorResponse(batch);
        if (response == null) return null;

        // Calculate total chicks born for this batch
        Chicken mother = batch.getSourceHen() != null ? batch.getSourceHen() : (batch.getEggBatch() != null ? batch.getEggBatch().getSourceHen() : null);

        Long batchHatchResultId = null;
        if (batch.getId() != null) {
            java.util.Optional<HatchResult> hatchResultOpt = hatchResultRepository.findByIncubatorBatchId(batch.getId());
            batchHatchResultId = hatchResultOpt.map(HatchResult::getId).orElse(null);
        }
        final Long finalBatchHatchResultId = batchHatchResultId;

        long chicksBorn = 0;
        if (mother != null) {
            String motherIdStr = ChickRegistrationServiceImpl.extractMotherHenId(mother);
            // Calculate mother batch sequence for this batch
            List<IncubatorBatch> motherBatches = incubatorBatchRepository.findAll().stream()
                    .filter(b -> (b.getSourceHen() != null && b.getSourceHen().getId().equals(mother.getId())) ||
                                 (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(mother.getId())))
                    .sorted(java.util.Comparator.comparing(IncubatorBatch::getId))
                    .toList();

            int batchSeq = 1;
            for (int i = 0; i < motherBatches.size(); i++) {
                if (motherBatches.get(i).getId().equals(batch.getId())) {
                    batchSeq = i + 1;
                    break;
                }
            }

            int yearShort = batch.getStartDate() != null ? batch.getStartDate().getYear() % 100 : LocalDate.now(IST_ZONE).getYear() % 100;
            String batchPrefix = String.format("%s-%02d-%02d-", motherIdStr, batchSeq, yearShort);

            chicksBorn = chickenRepository.findAll().stream()
                    .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                    .filter(c -> (c.getChickenCode() != null && c.getChickenCode().startsWith(batchPrefix)) ||
                                 (finalBatchHatchResultId != null && finalBatchHatchResultId.equals(c.getHatchResultId())) ||
                                 (c.getEggBatchId() != null && batch.getEggBatch() != null && c.getEggBatchId().equals(batch.getEggBatch().getId())))
                    .count();
        } else {
            chicksBorn = chickenRepository.findAll().stream()
                    .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                    .filter(c -> (finalBatchHatchResultId != null && finalBatchHatchResultId.equals(c.getHatchResultId())) ||
                                 (c.getEggBatchId() != null && batch.getEggBatch() != null && c.getEggBatchId().equals(batch.getEggBatch().getId())))
                    .count();
        }

        int totalEggs = response.getTotalEggs() != null ? response.getTotalEggs() : 0;
        int remaining = Math.max(0, totalEggs - (int) chicksBorn);

        response.setChicksBornCount((int) chicksBorn);
        response.setRemainingEggs(remaining);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<NaturalHatchingDTOs.EligibleHenHatchingResponse> getEligibleHensForNaturalHatching() {
        log.info("Fetching eligible hens for traditional natural hatching (threshold >= 8 undamaged eggs from current batch)");
        LocalDate todayIST = LocalDate.now(IST_ZONE);

        List<Chicken> activeFemaleHens = chickenRepository.findAll().stream()
                .filter(c -> (c.getStatus() == null || (c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD && c.getStatus() != ChickenStatus.INACTIVE))
                        && (c.getGender() == null || c.getGender() == Gender.FEMALE)
                        && c.getCategory() != ChickenCategory.CHICK
                        && c.getCategory() != ChickenCategory.ROOSTER)
                .toList();

        List<IncubatorBatch> activeBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .toList();

        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> result = new ArrayList<>();

        for (Chicken hen : activeFemaleHens) {
            // Strictly enforce lifecycle stage: Only hens in EGG_COLLECTION can be eligible for Natural Hatching
            HenLifecycleStage stage = poultryLifecycleService.deriveLifecycleStage(hen);
            if (stage != HenLifecycleStage.EGG_COLLECTION) {
                continue;
            }

            // Check if already has an active natural hatching batch
            boolean hasActive = activeBatches.stream()
                    .anyMatch(b -> b.getStatus() == IncubatorStatus.ACTIVE &&
                                  ((b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                                   (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())) ||
                                   (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(hen.getId()))));

            if (hasActive) {
                continue;
            }

            Optional<EggCollection> activeColOpt = eggCollectionRepository.findByFemaleChickenIdAndStatus(hen.getId(), EggCollectionStatus.ACTIVE);
            int currentBatchNumber = activeColOpt.map(EggCollection::getCurrentBatchNumber).orElse(1);

            // Calculate eggs strictly for the CURRENT batch
            List<EggItem> currentBatchItems = activeColOpt.isPresent()
                    ? eggItemRepository.findByFemaleChickenIdAndBatchNumber(hen.getId(), currentBatchNumber)
                    : java.util.Collections.emptyList();
            long totalEggs = currentBatchItems.size();
            long damagedEggs = currentBatchItems.stream()
                    .filter(i -> i.getEggQuality() == EggQuality.BROKEN || i.getEggQuality() == EggQuality.DAMAGED || i.getEggQuality() == EggQuality.CRACKED)
                    .count();
            long eligibleEggs = Math.max(0, totalEggs - damagedEggs);

            if (totalEggs == 0 && activeColOpt.isPresent() && activeColOpt.get().getTotalEggCount() != null) {
                totalEggs = activeColOpt.get().getTotalEggCount();
                damagedEggs = 0;
                eligibleEggs = totalEggs;
            }

            if (totalEggs == 0 && activeColOpt.isPresent()) {
                Optional<EggBatch> eggBatchOpt = eggBatchRepository.findBySourceHenIdAndBatchNumber(hen.getId(), currentBatchNumber);
                if (eggBatchOpt.isPresent()) {
                    EggBatch b = eggBatchOpt.get();
                    totalEggs = b.getTotalEggs() != null ? b.getTotalEggs() : 0;
                    damagedEggs = (b.getDamagedEggs() != null ? b.getDamagedEggs() : 0) + (b.getBrokenEggs() != null ? b.getBrokenEggs() : 0) + (b.getCrackedEggs() != null ? b.getCrackedEggs() : 0);
                    eligibleEggs = b.getGoodEggs() != null ? b.getGoodEggs() : Math.max(0, totalEggs - damagedEggs);
                }
            }

            if (totalEggs == 0) {
                LocalDate latestBatchStartDate = incubatorBatchRepository.findAll().stream()
                        .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                                     (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())))
                        .map(b -> b.getCompletedDate() != null ? b.getCompletedDate() :
                                  (b.getActualHatchDate() != null ? b.getActualHatchDate() : b.getStartDate()))
                        .filter(java.util.Objects::nonNull)
                        .max(LocalDate::compareTo)
                        .orElse(null);

                List<EggRecord> records = eggRecordRepository.findAll().stream()
                        .filter(r -> r.getHen() != null && (r.getHen().getId().equals(hen.getId()) || (hen.getChickenCode() != null && hen.getChickenCode().equals(r.getHen().getChickenCode()))))
                        .filter(r -> latestBatchStartDate == null || (r.getRecordDate() != null && r.getRecordDate().isAfter(latestBatchStartDate)))
                        .toList();
                if (!records.isEmpty()) {
                    totalEggs = records.stream().mapToLong(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
                    damagedEggs = records.stream().mapToLong(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
                    eligibleEggs = Math.max(0, totalEggs - damagedEggs);
                }
            }

            Long henFarmId = hen.getFarmId();
            int threshold = farmLifecycleRulesService.getNaturalHatchingEggThreshold(henFarmId);
            int incubationDays = farmLifecycleRulesService.getEggIncubationDays(henFarmId);

            // Threshold: At least configured eligible undamaged eggs from CURRENT batch
            if (eligibleEggs < threshold) {
                continue;
            }

            // Find active breeding pair for this hen to get paired rooster
            List<BreedingPair> activePairs = breedingPairRepository.findByFemaleChickenIdAndStatusIn(
                    hen.getId(), List.of(PairStatus.TRANSFERRED, PairStatus.READY_FOR_EGG_LAYING, PairStatus.ACTIVE)
            );
            BreedingPair activePair = !activePairs.isEmpty() ? activePairs.get(0) : null;
            Chicken pairedRooster = activePair != null ? activePair.getMaleChicken() : null;

            LocalDate latestCollectionDate = currentBatchItems.stream()
                    .map(EggItem::getCollectionDate)
                    .filter(java.util.Objects::nonNull)
                    .max(LocalDate::compareTo)
                    .orElse(todayIST);

            result.add(NaturalHatchingDTOs.EligibleHenHatchingResponse.builder()
                    .henId(hen.getId())
                    .henCode(hen.getChickenCode())
                    .henName(hen.getName())
                    .breed(hen.getBreed() != null ? hen.getBreed().name() : "COUNTRY_CHICKEN")
                    .henStatus(hen.getStatus() != null ? hen.getStatus().name() : "ACTIVE")
                    .pairedRoosterId(pairedRooster != null ? pairedRooster.getId() : null)
                    .pairedRoosterCode(pairedRooster != null ? pairedRooster.getChickenCode() : null)
                    .pairedRoosterName(pairedRooster != null ? pairedRooster.getName() : null)
                    .pairedRoosterBreed(pairedRooster != null && pairedRooster.getBreed() != null ? pairedRooster.getBreed().name() : (pairedRooster != null ? "COUNTRY_CHICKEN" : null))
                    .pairingStatus(activePair != null ? (activePair.getStatus() != null ? activePair.getStatus().name() : "ACTIVE") : "UNPAIRED")
                    .totalEggsCollected((int) totalEggs)
                    .damagedEggs((int) damagedEggs)
                    .notDamagedEggs((int) eligibleEggs)
                    .eligibleEggsAvailable((int) eligibleEggs)
                    .eggsNotKept(0)
                    .latestEggCollectionDate(latestCollectionDate)
                    .hasActiveHatchingBatch(false)
                    .activeHatchingBatchId(null)
                    .activeHatchingBatchCode(null)
                    .suggestedStartDate(todayIST)
                    .suggestedExpectedHatchDate(todayIST.plusDays(incubationDays))
                    .build());
        }

        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public NaturalHatchingDTOs.EligibleHenHatchingResponse getEligibleHatchingInfoForHen(Long henId) {
        log.info("Fetching eligible natural hatching info for hen ID: {}", henId);
        Chicken hen = chickenRepository.findById(henId)
                .orElseThrow(() -> new NotFoundException("Hen not found with ID: " + henId));

        // Find active breeding pair for this hen to get paired rooster
        List<BreedingPair> activePairs = breedingPairRepository.findByFemaleChickenIdAndStatusIn(
                henId, List.of(PairStatus.TRANSFERRED, PairStatus.READY_FOR_EGG_LAYING, PairStatus.ACTIVE)
        );
        BreedingPair activePair = !activePairs.isEmpty() ? activePairs.get(0) : null;
        Chicken pairedRooster = activePair != null ? activePair.getMaleChicken() : null;

        // Current batch calculations
        Optional<EggCollection> activeColOpt = eggCollectionRepository.findByFemaleChickenIdAndStatus(henId, EggCollectionStatus.ACTIVE);
        int currentBatchNumber = activeColOpt.map(EggCollection::getCurrentBatchNumber).orElse(1);

        List<EggItem> currentBatchItems = activeColOpt.isPresent()
                ? eggItemRepository.findByFemaleChickenIdAndBatchNumber(henId, currentBatchNumber)
                : java.util.Collections.emptyList();
        long totalEggs = currentBatchItems.size();
        long damagedEggs = currentBatchItems.stream()
                .filter(i -> i.getEggQuality() == EggQuality.BROKEN || i.getEggQuality() == EggQuality.DAMAGED || i.getEggQuality() == EggQuality.CRACKED)
                .count();
        long eligibleEggs = Math.max(0, totalEggs - damagedEggs);

        if (totalEggs == 0 && activeColOpt.isPresent() && activeColOpt.get().getTotalEggCount() != null) {
            totalEggs = activeColOpt.get().getTotalEggCount();
            damagedEggs = 0;
            eligibleEggs = totalEggs;
        }

        if (totalEggs == 0 && activeColOpt.isPresent()) {
            Optional<EggBatch> eggBatchOpt = eggBatchRepository.findBySourceHenIdAndBatchNumber(henId, currentBatchNumber);
            if (eggBatchOpt.isPresent()) {
                EggBatch b = eggBatchOpt.get();
                totalEggs = b.getTotalEggs() != null ? b.getTotalEggs() : 0;
                damagedEggs = (b.getDamagedEggs() != null ? b.getDamagedEggs() : 0) + (b.getBrokenEggs() != null ? b.getBrokenEggs() : 0) + (b.getCrackedEggs() != null ? b.getCrackedEggs() : 0);
                eligibleEggs = b.getGoodEggs() != null ? b.getGoodEggs() : Math.max(0, totalEggs - damagedEggs);
            }
        }

        if (totalEggs == 0) {
            LocalDate latestBatchStartDate = incubatorBatchRepository.findAll().stream()
                    .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(henId)) ||
                                 (b.getSourceHen() != null && b.getSourceHen().getId().equals(henId)))
                    .map(b -> b.getCompletedDate() != null ? b.getCompletedDate() :
                              (b.getActualHatchDate() != null ? b.getActualHatchDate() : b.getStartDate()))
                    .filter(java.util.Objects::nonNull)
                    .max(LocalDate::compareTo)
                    .orElse(null);

            List<EggRecord> records = eggRecordRepository.findAll().stream()
                    .filter(r -> r.getHen() != null && (r.getHen().getId().equals(henId) || (hen.getChickenCode() != null && hen.getChickenCode().equals(r.getHen().getChickenCode()))))
                    .filter(r -> latestBatchStartDate == null || (r.getRecordDate() != null && r.getRecordDate().isAfter(latestBatchStartDate)))
                    .toList();
            if (!records.isEmpty()) {
                totalEggs = records.stream().mapToLong(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
                damagedEggs = records.stream().mapToLong(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
                eligibleEggs = Math.max(0, totalEggs - damagedEggs);
            }
        }

        LocalDate latestCollectionDate = currentBatchItems.stream()
                .map(EggItem::getCollectionDate)
                .filter(java.util.Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElse(null);

        // Check if hen currently has an active natural hatch batch
        List<IncubatorBatch> activeBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(henId)) ||
                             (b.getSourceHen() != null && b.getSourceHen().getId().equals(henId)) ||
                             (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(henId)))
                .toList();

        boolean hasActive = !activeBatches.isEmpty();
        Long activeBatchId = hasActive ? activeBatches.get(0).getId() : null;
        String activeBatchCode = hasActive ? activeBatches.get(0).getBatchCode() : null;

        LocalDate todayIST = LocalDate.now(IST_ZONE);

        int detailIncubationDays = farmLifecycleRulesService.getEggIncubationDays(hen.getFarmId());
        return NaturalHatchingDTOs.EligibleHenHatchingResponse.builder()
                .henId(hen.getId())
                .henCode(hen.getChickenCode())
                .henName(hen.getName())
                .breed(hen.getBreed() != null ? hen.getBreed().name() : "COUNTRY_CHICKEN")
                .henStatus(hen.getStatus() != null ? hen.getStatus().name() : "ACTIVE")
                .pairedRoosterId(pairedRooster != null ? pairedRooster.getId() : null)
                .pairedRoosterCode(pairedRooster != null ? pairedRooster.getChickenCode() : null)
                .pairedRoosterName(pairedRooster != null ? pairedRooster.getName() : null)
                .pairedRoosterBreed(pairedRooster != null && pairedRooster.getBreed() != null ? pairedRooster.getBreed().name() : (pairedRooster != null ? "COUNTRY_CHICKEN" : null))
                .pairingStatus(activePair != null ? (activePair.getStatus() != null ? activePair.getStatus().name() : "ACTIVE") : "UNPAIRED")
                .totalEggsCollected((int) totalEggs)
                .damagedEggs((int) damagedEggs)
                .notDamagedEggs((int) eligibleEggs)
                .eligibleEggsAvailable((int) eligibleEggs)
                .eggsNotKept(0)
                .latestEggCollectionDate(latestCollectionDate)
                .hasActiveHatchingBatch(hasActive)
                .activeHatchingBatchId(activeBatchId)
                .activeHatchingBatchCode(activeBatchCode)
                .suggestedStartDate(todayIST)
                .suggestedExpectedHatchDate(todayIST.plusDays(detailIncubationDays))
                .build();
    }

    @Override
    @Transactional
    public IncubatorResponse startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest request) {
        log.info("Starting Natural Hatching workflow for Hen ID: {}, Eggs Kept: {}",
                request.getHenId(), request.getEggsKeptForHatching());

        Chicken hen = chickenRepository.findById(request.getHenId())
                .orElseThrow(() -> new NotFoundException("Hen not found with ID: " + request.getHenId()));

        // Guard: Prevent duplicate active batch
        List<IncubatorBatch> activeBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.ACTIVE)
                .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                             (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())) ||
                             (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(hen.getId())))
                .toList();

        if (!activeBatches.isEmpty()) {
            throw new DuplicateRecordException("This hen already has an active natural hatching batch.");
        }

        // Strictly enforce lifecycle stage: Only hens in EGG_COLLECTION can start Natural Hatching
        HenLifecycleStage currentStage = poultryLifecycleService.deriveLifecycleStage(hen);
        if (currentStage != HenLifecycleStage.EGG_COLLECTION) {
            throw new ValidationException("Hen " + hen.getChickenCode() + " is currently in " + currentStage + " stage. Only hens in EGG_COLLECTION stage can start natural hatching.");
        }

        // Calculate eggs strictly for the CURRENT batch
        Optional<EggCollection> activeColOpt = eggCollectionRepository.findByFemaleChickenIdAndStatus(hen.getId(), EggCollectionStatus.ACTIVE);
        int currentBatchNumber = activeColOpt.map(EggCollection::getCurrentBatchNumber).orElse(1);

        List<EggItem> currentBatchItems = eggItemRepository.findByFemaleChickenIdAndBatchNumber(hen.getId(), currentBatchNumber);
        long totalEggs = currentBatchItems.size();
        long damagedEggs = currentBatchItems.stream()
                .filter(i -> i.getEggQuality() == EggQuality.BROKEN || i.getEggQuality() == EggQuality.DAMAGED || i.getEggQuality() == EggQuality.CRACKED)
                .count();
        long eligibleEggs = Math.max(0, totalEggs - damagedEggs);

        if (totalEggs == 0 && activeColOpt.isPresent() && activeColOpt.get().getTotalEggCount() != null) {
            totalEggs = activeColOpt.get().getTotalEggCount();
            damagedEggs = 0;
            eligibleEggs = totalEggs;
        }

        if (totalEggs == 0) {
            Optional<EggBatch> eggBatchOpt = eggBatchRepository.findBySourceHenIdAndBatchNumber(hen.getId(), currentBatchNumber);
            if (eggBatchOpt.isPresent()) {
                EggBatch b = eggBatchOpt.get();
                totalEggs = b.getTotalEggs() != null ? b.getTotalEggs() : 0;
                damagedEggs = (b.getDamagedEggs() != null ? b.getDamagedEggs() : 0) + (b.getBrokenEggs() != null ? b.getBrokenEggs() : 0) + (b.getCrackedEggs() != null ? b.getCrackedEggs() : 0);
                eligibleEggs = b.getGoodEggs() != null ? b.getGoodEggs() : Math.max(0, totalEggs - damagedEggs);
            }
        }

        if (totalEggs == 0) {
            LocalDate latestBatchStartDate = incubatorBatchRepository.findAll().stream()
                    .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                                 (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())))
                    .map(b -> b.getCompletedDate() != null ? b.getCompletedDate() :
                              (b.getActualHatchDate() != null ? b.getActualHatchDate() : b.getStartDate()))
                    .filter(java.util.Objects::nonNull)
                    .max(LocalDate::compareTo)
                    .orElse(null);

            List<EggRecord> records = eggRecordRepository.findAll().stream()
                    .filter(r -> r.getHen() != null && (r.getHen().getId().equals(hen.getId()) || (hen.getChickenCode() != null && hen.getChickenCode().equals(r.getHen().getChickenCode()))))
                    .filter(r -> latestBatchStartDate == null || (r.getRecordDate() != null && r.getRecordDate().isAfter(latestBatchStartDate)))
                    .toList();
            if (!records.isEmpty()) {
                totalEggs = records.stream().mapToLong(r -> r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0).sum();
                damagedEggs = records.stream().mapToLong(r -> r.getDamagedEggs() != null ? r.getDamagedEggs() : 0).sum();
                eligibleEggs = Math.max(0, totalEggs - damagedEggs);
            }
        }

        Long henFarmId = hen.getFarmId();
        int threshold = farmLifecycleRulesService.getNaturalHatchingEggThreshold(henFarmId);
        int incubationDays = farmLifecycleRulesService.getEggIncubationDays(henFarmId);

        if (eligibleEggs < threshold) {
            throw new ValidationException("A minimum of " + threshold + " undamaged eggs from the current batch is required to start natural hatching. Current eligible eggs: " + eligibleEggs);
        }

        int eggsKept = request.getEggsKeptForHatching() != null ? request.getEggsKeptForHatching() : 0;
        if (eggsKept < threshold) {
            throw new ValidationException("At least " + threshold + " eggs must be kept for natural hatching.");
        }
        if (eggsKept > eligibleEggs) {
            throw new ValidationException("Eggs kept for hatching (" + eggsKept + ") cannot exceed the available eligible eggs (" + eligibleEggs + ").");
        }

        int remainingEggs = (int) (eligibleEggs - eggsKept);

        LocalDate startDate = LocalDate.now(IST_ZONE);
        LocalDate expectedHatchDate = startDate.plusDays(incubationDays);

        // Retrieve paired rooster if any
        List<BreedingPair> activePairs = breedingPairRepository.findByFemaleChickenIdAndStatusIn(
                hen.getId(), List.of(PairStatus.TRANSFERRED, PairStatus.READY_FOR_EGG_LAYING, PairStatus.ACTIVE)
        );
        BreedingPair pair = !activePairs.isEmpty() ? activePairs.get(0) : null;
        Chicken pairedRooster = pair != null ? pair.getMaleChicken() : null;

        // Sequence number for batch code
        long existingBatchCountForHen = incubatorBatchRepository.findAll().stream()
                .filter(b -> (b.getBroodyHen() != null && b.getBroodyHen().getId().equals(hen.getId())) ||
                             (b.getSourceHen() != null && b.getSourceHen().getId().equals(hen.getId())))
                .count();

        String henCodeClean = hen.getChickenCode() != null ? hen.getChickenCode().replace("CHK-", "").replace("-", "") : String.valueOf(hen.getId());
        String eggBatchCode = String.format("EB-NAT-%s-%02d", henCodeClean, existingBatchCountForHen + 1);
        String incubatorBatchCode = String.format("HB-NAT-%s-%02d", henCodeClean, existingBatchCountForHen + 1);

        // Ensure unique batch code
        if (incubatorBatchRepository.existsByBatchCode(incubatorBatchCode)) {
            incubatorBatchCode = String.format("HB-NAT-%s-%02d-%d", henCodeClean, existingBatchCountForHen + 1, System.currentTimeMillis() % 1000);
        }

        EggBatch eggBatch = EggBatch.builder()
                .batchCode(eggBatchCode)
                .batchDate(startDate)
                .sourceHen(hen)
                .maleChicken(pairedRooster)
                .breedingPair(pair)
                .totalEggs(eggsKept)
                .goodEggs(eggsKept)
                .damagedEggs(0)
                .status(EggBatchStatus.INCUBATING)
                .purpose(EggPurpose.HATCHING)
                .expectedHatchDate(expectedHatchDate)
                .remarks("Created for Natural Brooding by " + hen.getChickenCode())
                .build();

        EggBatch savedEggBatch = eggBatchRepository.save(eggBatch);

        String currentUser = SecurityUtils.getCurrentUsername().orElse("Worker");

        IncubatorBatch batch = IncubatorBatch.builder()
                .batchCode(incubatorBatchCode)
                .eggBatch(savedEggBatch)
                .sourceHen(hen)
                .broodyHen(hen)
                .maleChicken(pairedRooster)
                .breedingPair(pair)
                .incubationMethod(IncubationMethod.NATURAL_BROODING)
                .startDate(startDate)
                .expectedHatchDate(expectedHatchDate)
                .status(IncubatorStatus.ACTIVE)
                .notes(request.getNotes() != null ? request.getNotes() : "Natural brooding started.")
                .totalEggsCollected((int) totalEggs)
                .damagedEggs((int) damagedEggs)
                .notDamagedEggs((int) eligibleEggs)
                .eligibleEggs((int) eligibleEggs)
                .eggsKeptForHatching(eggsKept)
                .remainingEggs(remainingEggs)
                .startedBy(currentUser)
                .build();

        IncubatorBatch savedBatch = incubatorBatchRepository.save(batch);

        // Update Mother Hen status to BROODER, stage to HATCHING and mark active egg collection as TRANSFERRED
        hen.setStatus(ChickenStatus.BROODER);
        hen.setLifecycleStage(HenLifecycleStage.HATCHING);
        chickenRepository.save(hen);
        poultryLifecycleService.syncHenLifecycleStage(hen.getId());

        eggCollectionRepository.findByFemaleChickenIdAndStatus(hen.getId(), EggCollectionStatus.ACTIVE)
                .ifPresent(col -> {
                    col.setStatus(EggCollectionStatus.TRANSFERRED);
                    eggCollectionRepository.save(col);
                });

        // Immediately purge hen from today's egg collection queue and notifications
        LocalDate todayIST = LocalDate.now(IST_ZONE);
        eggCollectionQueueRepository.findFirstByQueueDateAndChickenId(todayIST, hen.getId())
                .ifPresent(eggCollectionQueueRepository::delete);
        eggCollectionNotificationRepository.findFirstByChickenIdAndNotificationDate(hen.getId(), todayIST)
                .ifPresent(eggCollectionNotificationRepository::delete);

        // Create Timeline / Audit Event on the Hen
        ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                .chicken(hen)
                .title("Eggs Selected for Hatching")
                .description(String.format("Hen %s started natural hatching batch %s. Total available: %d, Damaged: %d, Eligible: %d, Kept for hatch: %d, Remaining: %d.",
                        hen.getChickenCode(), savedBatch.getBatchCode(), totalEggs, damagedEggs, eligibleEggs, eggsKept, remainingEggs))
                .eventType("EGGS_SELECTED_FOR_HATCHING")
                .createdBy(currentUser)
                .build();
        chickenTimelineRepository.save(event);

        log.info("AUDIT: EGGS_SELECTED_FOR_HATCHING. Batch: {}, Hen: {}, Kept: {}, Remaining: {}",
                savedBatch.getBatchCode(), hen.getChickenCode(), eggsKept, remainingEggs);

        return buildNaturalHatchingResponse(savedBatch);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChickenSummaryResponse> getChicksForBatch(Long batchId) {
        IncubatorBatch batch = incubatorBatchRepository.findById(batchId)
                .orElseThrow(() -> new NotFoundException("Batch not found with ID: " + batchId));
        
        List<ChickenSummaryResponse> chicks = new ArrayList<>();
        
        Chicken mother = batch.getSourceHen() != null ? batch.getSourceHen() : (batch.getEggBatch() != null ? batch.getEggBatch().getSourceHen() : null);

        List<Chicken> chickenEntities;
        
        if (mother != null) {
            String motherIdStr = ChickRegistrationServiceImpl.extractMotherHenId(mother);
            List<IncubatorBatch> motherBatches = incubatorBatchRepository.findAll().stream()
                    .filter(b -> (b.getSourceHen() != null && b.getSourceHen().getId().equals(mother.getId())) ||
                                 (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(mother.getId())))
                    .sorted(java.util.Comparator.comparing(IncubatorBatch::getId))
                    .toList();

            int batchSeq = 1;
            for (int i = 0; i < motherBatches.size(); i++) {
                if (motherBatches.get(i).getId().equals(batch.getId())) {
                    batchSeq = i + 1;
                    break;
                }
            }

            int yearShort = batch.getStartDate() != null ? batch.getStartDate().getYear() % 100 : LocalDate.now(IST_ZONE).getYear() % 100;
            String batchPrefix = String.format("%s-%02d-%02d-", motherIdStr, batchSeq, yearShort);

            chickenEntities = chickenRepository.findAll().stream()
                    .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                    .filter(c -> (c.getChickenCode() != null && c.getChickenCode().startsWith(batchPrefix)) ||
                                 (batch.getEggBatch() != null && c.getEggBatchId() != null && c.getEggBatchId().equals(batch.getEggBatch().getId())))
                    .toList();
        } else {
            chickenEntities = chickenRepository.findAll().stream()
                    .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                    .filter(c -> (batch.getEggBatch() != null && c.getEggBatchId() != null && c.getEggBatchId().equals(batch.getEggBatch().getId())))
                    .toList();
        }
        
        java.util.Optional<HatchResult> hatchResultOpt = hatchResultRepository.findByIncubatorBatchId(batchId);
        if (hatchResultOpt.isPresent()) {
            List<Chicken> hrChicks = chickenRepository.findByHatchResultId(hatchResultOpt.get().getId());
            for (Chicken c : hrChicks) {
                if (chickenEntities.stream().noneMatch(existing -> existing.getId().equals(c.getId()))) {
                    chicks.add(chickenMapper.toSummaryResponse(c));
                }
            }
        } else {
            for (Chicken c : chickenEntities) {
                chicks.add(chickenMapper.toSummaryResponse(c));
            }
            return chicks;
        }
        
        for (Chicken c : chickenEntities) {
            chicks.add(chickenMapper.toSummaryResponse(c));
        }
        
        return chicks;
    }
}
