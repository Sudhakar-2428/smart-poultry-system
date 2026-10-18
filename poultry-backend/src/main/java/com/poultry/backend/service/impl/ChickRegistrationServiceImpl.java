package com.poultry.backend.service.impl;

import com.poultry.backend.dto.ChickRegistrationDTOs;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.ChickRegistrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChickRegistrationServiceImpl implements ChickRegistrationService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final IncubatorBatchRepository incubatorBatchRepository;
    private final HatchResultRepository hatchResultRepository;
    private final EggBatchRepository eggBatchRepository;
    private final ChickenRepository chickenRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final BreedingPairRepository breedingPairRepository;
    private final com.poultry.backend.service.PoultryLifecycleService poultryLifecycleService;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;
    private final com.poultry.backend.security.FarmSecurityContext farmSecurityContext;

    private final Object registrationLock = new Object();

    private static final java.util.regex.Pattern PURCHASED_BIRD_CODE_PATTERN = java.util.regex.Pattern.compile("^\\d{4}-\\d{2}-(\\d+)$");

    public static String extractMotherHenId(Chicken mother) {
        if (mother == null) return "000";
        String code = mother.getChickenCode();
        if (code != null && !code.trim().isEmpty()) {
            code = code.trim();
            // 1. Check purchased bird ID format: YYYY-MM-SEQUENCE e.g. 2026-05-159 or 2026-05-001
            java.util.regex.Matcher purchasedMatcher = PURCHASED_BIRD_CODE_PATTERN.matcher(code);
            if (purchasedMatcher.matches()) {
                String seqPart = purchasedMatcher.group(1);
                try {
                    long idNum = Long.parseLong(seqPart);
                    return String.valueOf(idNum);
                } catch (NumberFormatException ignored) {
                    return seqPart;
                }
            }

            // 2. Check farm-born chicken code format: CHK-000213
            String digitsOnly = code.replaceAll("\\D+", "");
            if (!digitsOnly.isEmpty()) {
                try {
                    long idNum = Long.parseLong(digitsOnly);
                    return String.valueOf(idNum);
                } catch (NumberFormatException ignored) {
                    return digitsOnly;
                }
            }
        }
        return mother.getId() != null ? String.valueOf(mother.getId()) : "000";
    }

    private int calculateMotherBatchSequence(Chicken mother, IncubatorBatch currentIncubatorBatch) {
        if (mother == null) return 1;

        List<IncubatorBatch> motherBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> (b.getSourceHen() != null && b.getSourceHen().getId().equals(mother.getId())) ||
                             (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(mother.getId())))
                .sorted(java.util.Comparator.comparing(IncubatorBatch::getId))
                .toList();

        if (currentIncubatorBatch != null) {
            for (int idx = 0; idx < motherBatches.size(); idx++) {
                if (motherBatches.get(idx).getId().equals(currentIncubatorBatch.getId())) {
                    return idx + 1;
                }
            }
            return motherBatches.size() + 1;
        }

        if (!motherBatches.isEmpty()) {
            return motherBatches.size();
        }

        long eggBatchCount = eggBatchRepository.findAll().stream()
                .filter(b -> b.getSourceHen() != null && b.getSourceHen().getId().equals(mother.getId()))
                .count();

        return Math.max(1, (int) eggBatchCount);
    }

    private int getNextChickSequence(String batchPrefix) {
        List<Chicken> existing = chickenRepository.findAll().stream()
                .filter(c -> c.getChickenCode() != null && c.getChickenCode().startsWith(batchPrefix))
                .toList();

        int maxSeq = 0;
        for (Chicken c : existing) {
            String code = c.getChickenCode();
            String seqPart = code.substring(batchPrefix.length());
            try {
                int seq = Integer.parseInt(seqPart);
                if (seq > maxSeq) {
                    maxSeq = seq;
                }
            } catch (NumberFormatException ignored) {}
        }
        return maxSeq + 1;
    }

    @Override
    @Transactional
    public ChickRegistrationDTOs.ChickRegistrationSummaryResponse registerChicksForHatchBatch(Long incubatorBatchId) {
        log.info("Starting Automatic Chick Registration for Incubator Batch ID: {}", incubatorBatchId);

        IncubatorBatch batch = incubatorBatchRepository.findById(incubatorBatchId)
                .orElseThrow(() -> new NotFoundException("Incubator batch not found with ID: " + incubatorBatchId));

        HatchResult hatchResult = hatchResultRepository.findByIncubatorBatchId(incubatorBatchId)
                .orElseThrow(() -> new NotFoundException("Hatch result not found for Incubator Batch ID: " + incubatorBatchId));

        int healthyChicksCount = hatchResult.getHealthyChicks() != null ? hatchResult.getHealthyChicks() : (hatchResult.getHatchedChicks() != null ? hatchResult.getHatchedChicks() : 0);

        if (healthyChicksCount <= 0) {
            log.info("No healthy chicks to register for Hatch Batch Code: {}", batch.getBatchCode());
            return ChickRegistrationDTOs.ChickRegistrationSummaryResponse.builder()
                    .hatchBatchCode(batch.getBatchCode())
                    .totalRegisteredChicks(0)
                    .registeredChicks(List.of())
                    .build();
        }

        Chicken mother = batch.getSourceHen() != null ? batch.getSourceHen() : (batch.getEggBatch() != null ? batch.getEggBatch().getSourceHen() : null);
        Chicken father = batch.getMaleChicken() != null ? batch.getMaleChicken() : (batch.getEggBatch() != null ? batch.getEggBatch().getMaleChicken() : null);
        BreedingPair pair = batch.getBreedingPair() != null ? batch.getBreedingPair() : (batch.getEggBatch() != null ? batch.getEggBatch().getBreedingPair() : null);
        EggBatch eggBatch = batch.getEggBatch();

        LocalDate birthDate = hatchResult.getRecordedDate() != null ? hatchResult.getRecordedDate() : LocalDate.now(IST_ZONE);

        return processChickRegistrationInternal(mother, father, pair, eggBatch, batch, hatchResult, healthyChicksCount, birthDate, "Automatically registered from Hatch Batch " + batch.getBatchCode());
    }

    @Override
    @Transactional
    public ChickRegistrationDTOs.ChickRegistrationSummaryResponse registerChicks(ChickRegistrationDTOs.RegisterChicksRequest request) {
        if (request == null || request.getCount() == null || request.getCount() <= 0) {
            throw new ValidationException("Count must be greater than 0");
        }

        Chicken mother = null;
        if (request.getMotherId() != null) {
            mother = chickenRepository.findById(request.getMotherId())
                    .orElseThrow(() -> new NotFoundException("Mother Hen not found with ID: " + request.getMotherId()));
        } else if (request.getMotherCode() != null) {
            mother = chickenRepository.findByChickenCode(request.getMotherCode())
                    .orElseThrow(() -> new NotFoundException("Mother Hen not found with code: " + request.getMotherCode()));
        }

        if (mother == null) {
            throw new ValidationException("Mother Hen ID or code is required for chick registration");
        }

        IncubatorBatch batch = null;
        if (request.getIncubatorBatchId() != null) {
            batch = incubatorBatchRepository.findById(request.getIncubatorBatchId()).orElse(null);
        }

        EggBatch eggBatch = null;
        if (request.getEggBatchId() != null) {
            eggBatch = eggBatchRepository.findById(request.getEggBatchId()).orElse(null);
        } else if (batch != null) {
            eggBatch = batch.getEggBatch();
        }

        Chicken father = batch != null && batch.getMaleChicken() != null ? batch.getMaleChicken() : (eggBatch != null ? eggBatch.getMaleChicken() : null);
        BreedingPair pair = batch != null && batch.getBreedingPair() != null ? batch.getBreedingPair() : (eggBatch != null ? eggBatch.getBreedingPair() : null);

        LocalDate birthDate = request.getHatchDate() != null ? request.getHatchDate() : LocalDate.now(IST_ZONE);

        String remarks = request.getRemarks() != null ? request.getRemarks() : "Registered chick";

        HatchResult hatchResult = null;
        if (batch != null) {
            hatchResult = hatchResultRepository.findByIncubatorBatchId(batch.getId()).orElse(null);
        }

        return processChickRegistrationInternal(mother, father, pair, eggBatch, batch, hatchResult, request.getCount(), birthDate, remarks);
    }

    private ChickRegistrationDTOs.ChickRegistrationSummaryResponse processChickRegistrationInternal(
            Chicken mother, Chicken father, BreedingPair pair, EggBatch eggBatch,
            IncubatorBatch batch, HatchResult hatchResult, int count, LocalDate birthDate, String remarks) {

        synchronized (registrationLock) {
            String motherIdStr = extractMotherHenId(mother);
            int hatchBatchSeq = calculateMotherBatchSequence(mother, batch);
            int yearShort = birthDate.getYear() % 100;

            String batchPrefix = String.format("%s-%02d-%02d-", motherIdStr, hatchBatchSeq, yearShort);
            int startSeq = getNextChickSequence(batchPrefix);

            Breed chickBreed = mother != null && mother.getBreed() != null ? mother.getBreed() : Breed.COUNTRY_CHICKEN;

            List<ChickRegistrationDTOs.RegisteredChickDTO> registeredDTOs = new ArrayList<>();

            for (int i = 0; i < count; i++) {
                int currentChickSeq = startSeq + i;
                String registrationId = String.format("%s-%02d-%02d-%02d", motherIdStr, hatchBatchSeq, yearShort, currentChickSeq);

                while (chickenRepository.existsByChickenCode(registrationId)) {
                    currentChickSeq++;
                    registrationId = String.format("%s-%02d-%02d-%02d", motherIdStr, hatchBatchSeq, yearShort, currentChickSeq);
                }

                Chicken chick = Chicken.builder()
                        .chickenCode(registrationId)
                        .motherId(mother != null ? mother.getId() : null)
                        .fatherId(father != null ? father.getId() : null)
                        .pairId(pair != null ? pair.getId() : null)
                        .eggBatchId(eggBatch != null ? eggBatch.getId() : null)
                        .hatchResultId(hatchResult != null ? hatchResult.getId() : null)
                        .breed(chickBreed)
                        .category(ChickenCategory.CHICK)
                        .gender(Gender.UNKNOWN)
                        .origin(ChickenOrigin.FARM_BORN)
                        .dateOfBirth(birthDate)
                        .healthStatus(HealthStatus.HEALTHY)
                        .status(ChickenStatus.ACTIVE)
                        .saleEligibility(mother != null ? mother.getSaleEligibility() : (eggBatch != null ? eggBatch.getSaleEligibility() : SaleEligibility.AVAILABLE_FOR_SALE))
                        .saleEligibilityReason(mother != null ? mother.getSaleEligibilityReason() : (eggBatch != null ? eggBatch.getSaleEligibilityReason() : null))
                        .remarks(remarks)
                        .build();

                Chicken savedChick = chickenRepository.save(chick);

                String qrCodeUrl = "/flock.html?id=" + savedChick.getId();

                ChickenTimelineEvent event1 = ChickenTimelineEvent.builder()
                        .chicken(savedChick)
                        .title("Chick Registered")
                        .description("Farm-born chick registered with Permanent Registration ID: " + savedChick.getChickenCode())
                        .eventType("CHICK_REGISTERED")
                        .createdBy("System")
                        .build();
                chickenTimelineRepository.save(event1);

                registeredDTOs.add(ChickRegistrationDTOs.RegisteredChickDTO.builder()
                        .id(savedChick.getId())
                        .chickenCode(savedChick.getChickenCode())
                        .motherId(mother != null ? mother.getId() : null)
                        .motherCode(mother != null ? mother.getChickenCode() : null)
                        .motherName(mother != null ? mother.getName() : null)
                        .fatherId(father != null ? father.getId() : null)
                        .fatherCode(father != null ? father.getChickenCode() : null)
                        .fatherName(father != null ? father.getName() : null)
                        .breed(savedChick.getBreed())
                        .category(savedChick.getCategory())
                        .gender(savedChick.getGender())
                        .origin(savedChick.getOrigin() != null ? savedChick.getOrigin().name() : "FARM_BORN")
                        .dateOfBirth(savedChick.getDateOfBirth())
                        .healthStatus(savedChick.getHealthStatus())
                        .status(savedChick.getStatus())
                        .hatchBatchCode(batch != null ? batch.getBatchCode() : null)
                        .eggBatchCode(eggBatch != null ? eggBatch.getBatchCode() : null)
                        .pairingCode(pair != null ? pair.getPairCode() : null)
                        .qrCodeUrl(qrCodeUrl)
                        .build());
            }

            if (mother != null) {
                ChickenTimelineEvent motherEvent = ChickenTimelineEvent.builder()
                        .chicken(mother)
                        .title("Chicks Registered")
                        .description("Registered " + count + " chicks (Batch " + String.format("%02d", hatchBatchSeq) + ").")
                        .eventType("CHICKS_REGISTERED")
                        .createdBy("System")
                        .build();
                chickenTimelineRepository.save(motherEvent);
            }

            String batchCodeStr = batch != null ? batch.getBatchCode() : String.format("%s-%02d-%02d", motherIdStr, hatchBatchSeq, yearShort);

            return ChickRegistrationDTOs.ChickRegistrationSummaryResponse.builder()
                    .hatchBatchCode(batchCodeStr)
                    .totalRegisteredChicks(count)
                    .motherHenCode(mother != null ? mother.getChickenCode() : null)
                    .fatherRoosterCode(father != null ? father.getChickenCode() : null)
                    .hatchBatchSequence(hatchBatchSeq)
                    .registeredChicks(registeredDTOs)
                    .build();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ChickRegistrationDTOs.ParentChickStatsResponse getParentChickStats(Long chickenId) {
        Chicken chicken = chickenRepository.findById(chickenId)
                .orElseThrow(() -> new NotFoundException("Chicken not found with ID: " + chickenId));

        boolean isHen = chicken.getGender() == Gender.FEMALE;

        long totalChicksProduced = isHen
                ? chickenRepository.countByMotherId(chickenId)
                : chickenRepository.countByFatherId(chickenId);

        long totalHatchBatches = incubatorBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == IncubatorStatus.COMPLETED)
                .filter(b -> (isHen && ((b.getSourceHen() != null && b.getSourceHen().getId().equals(chickenId)) ||
                                        (b.getEggBatch() != null && b.getEggBatch().getSourceHen() != null && b.getEggBatch().getSourceHen().getId().equals(chickenId)))) ||
                             (!isHen && ((b.getMaleChicken() != null && b.getMaleChicken().getId().equals(chickenId)) ||
                                         (b.getEggBatch() != null && b.getEggBatch().getMaleChicken() != null && b.getEggBatch().getMaleChicken().getId().equals(chickenId)))))
                .count();

        long partnerHensCount = 0;
        if (!isHen) {
            partnerHensCount = breedingPairRepository.findAll().stream()
                    .filter(p -> p.getMaleChicken() != null && p.getMaleChicken().getId().equals(chickenId))
                    .map(p -> p.getFemaleChicken().getId())
                    .distinct()
                    .count();
        }

        return ChickRegistrationDTOs.ParentChickStatsResponse.builder()
                .chickenId(chicken.getId())
                .chickenCode(chicken.getChickenCode())
                .name(chicken.getName())
                .gender(chicken.getGender() != null ? chicken.getGender().name() : "FEMALE")
                .totalHatchBatches(totalHatchBatches)
                .totalChicksProduced(totalChicksProduced)
                .currentHatchChicks(totalChicksProduced)
                .partnerHensCount(partnerHensCount)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ChickRegistrationDTOs.ChickReportDTO getChickReport(String reportType, Long filterId) {
        List<Chicken> chicksList = chickenRepository.findAll().stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .toList();

        if ("MOTHER".equalsIgnoreCase(reportType) && filterId != null) {
            chicksList = chicksList.stream().filter(c -> c.getMotherId() != null && c.getMotherId().equals(filterId)).toList();
        } else if ("FATHER".equalsIgnoreCase(reportType) && filterId != null) {
            chicksList = chicksList.stream().filter(c -> c.getFatherId() != null && c.getFatherId().equals(filterId)).toList();
        }

        List<ChickRegistrationDTOs.RegisteredChickDTO> registered = chicksList.stream().map(c -> {
            Chicken mother = c.getMotherId() != null ? chickenRepository.findById(c.getMotherId()).orElse(null) : null;
            Chicken father = c.getFatherId() != null ? chickenRepository.findById(c.getFatherId()).orElse(null) : null;

            return ChickRegistrationDTOs.RegisteredChickDTO.builder()
                    .id(c.getId())
                    .chickenCode(c.getChickenCode())
                    .motherId(c.getMotherId())
                    .motherCode(mother != null ? mother.getChickenCode() : null)
                    .motherName(mother != null ? mother.getName() : null)
                    .fatherId(c.getFatherId())
                    .fatherCode(father != null ? father.getChickenCode() : null)
                    .fatherName(father != null ? father.getName() : null)
                    .breed(c.getBreed())
                    .category(c.getCategory())
                    .gender(c.getGender())
                    .origin(c.getOrigin() != null ? c.getOrigin().name() : "FARM_BORN")
                    .dateOfBirth(c.getDateOfBirth())
                    .healthStatus(c.getHealthStatus())
                    .status(c.getStatus())
                    .qrCodeUrl("/flock.html?id=" + c.getId())
                    .build();
        }).toList();

        long healthyCount = registered.stream().filter(r -> r.getHealthStatus() == HealthStatus.HEALTHY).count();
        double healthyPct = registered.size() > 0 ? (healthyCount * 100.0 / registered.size()) : 0.0;

        return ChickRegistrationDTOs.ChickReportDTO.builder()
                .reportTitle(reportType.toUpperCase() + " Chick Registration Report")
                .groupName(reportType)
                .totalChicks((long) registered.size())
                .healthyPercentage(healthyPct)
                .chicks(registered)
                .build();
    }

    // ============================================================
    // MODULE 3 — CHICKS WITH HEN & SEPARATION METHODS
    // ============================================================

    @Override
    @Transactional(readOnly = true)
    public ChickRegistrationDTOs.ChickWithHenSummaryDTO getChicksWithHenForMother(Long motherId) {
        log.info("Fetching chicks with hen for mother ID: {}", motherId);

        Chicken mother = chickenRepository.findById(motherId)
                .orElseThrow(() -> new NotFoundException("Mother Hen not found with ID: " + motherId));

        List<Chicken> chicksWithMother = chickenRepository.findAll().stream()
                .filter(c -> c.getMotherId() != null && c.getMotherId().equals(motherId))
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .filter(c -> "WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()) || c.getChickStatus() == null)
                .toList();

        LocalDate todayInIst = LocalDate.now(IST_ZONE);

        List<ChickRegistrationDTOs.RegisteredChickDTO> chickDTOs = chicksWithMother.stream().map(c -> {
            long ageInDays = c.getDateOfBirth() != null ? java.time.temporal.ChronoUnit.DAYS.between(c.getDateOfBirth(), todayInIst) : 0;
            int sepDays = farmLifecycleRulesService.getChickSeparationDays(mother.getFarmId());
            boolean eligible = ageInDays >= sepDays;
            String statusLabel = eligible ? "READY_FOR_SEPARATION" : "WITH_MOTHER";

            return ChickRegistrationDTOs.RegisteredChickDTO.builder()
                    .id(c.getId())
                    .chickenCode(c.getChickenCode())
                    .motherId(mother.getId())
                    .motherCode(mother.getChickenCode())
                    .motherName(mother.getName())
                    .breed(c.getBreed())
                    .category(c.getCategory())
                    .gender(c.getGender())
                    .origin(c.getOrigin() != null ? c.getOrigin().name() : "FARM_BORN")
                    .dateOfBirth(c.getDateOfBirth())
                    .healthStatus(c.getHealthStatus())
                    .status(c.getStatus())
                    .ageInDays((int) ageInDays)
                    .isEligibleForSeparation(eligible)
                    .chickStatus(statusLabel)
                    .qrCodeUrl("/flock.html?id=" + c.getId())
                    .build();
        }).toList();

        long readyCount = chickDTOs.stream().filter(c -> Boolean.TRUE.equals(c.getIsEligibleForSeparation())).count();
        double avgAge = chickDTOs.stream().mapToInt(c -> c.getAgeInDays() != null ? c.getAgeInDays() : 0).average().orElse(0.0);

        return ChickRegistrationDTOs.ChickWithHenSummaryDTO.builder()
                .motherId(mother.getId())
                .motherCode(mother.getChickenCode())
                .motherName(mother.getName())
                .totalChicksWithHen(chickDTOs.size())
                .readyForSeparationCount((int) readyCount)
                .averageAgeInDays((int) Math.round(avgAge))
                .chicks(chickDTOs)
                .build();
    }

    @Override
    @Transactional
    @CacheEvict(value = "chickens", allEntries = true)
    public ChickRegistrationDTOs.SeparateChicksResponse separateChicks(ChickRegistrationDTOs.SeparateChicksRequest request, String currentUser) {
        log.info("Processing chick separation request for mother ID: {}, chick IDs: {}",
                request != null ? request.getMotherId() : null, request != null ? request.getChickIds() : null);

        if (request == null || request.getMotherId() == null || request.getChickIds() == null || request.getChickIds().isEmpty()) {
            throw new ValidationException("Mother ID and at least one chick ID are required for separation");
        }

        Chicken mother = chickenRepository.findById(request.getMotherId())
                .orElseThrow(() -> new NotFoundException("Mother Hen not found with ID: " + request.getMotherId()));

        LocalDate todayInIst = LocalDate.now(IST_ZONE);

        List<Chicken> requestedChicks = chickenRepository.findAllById(request.getChickIds());
        if (requestedChicks.size() != request.getChickIds().size()) {
            throw new NotFoundException("One or more requested chick IDs were not found");
        }

        List<ChickRegistrationDTOs.RegisteredChickDTO> separatedDTOs = new ArrayList<>();

        for (Chicken chick : requestedChicks) {
            // Verify mother relationship
            if (chick.getMotherId() == null || !chick.getMotherId().equals(mother.getId())) {
                throw new ValidationException("Chick " + chick.getChickenCode() + " does not belong to mother hen " + mother.getChickenCode());
            }

            // Duplicate separation protection
            if ("SEPARATED".equalsIgnoreCase(chick.getChickStatus()) || chick.getSeparationDate() != null) {
                throw new ValidationException("Chick " + chick.getChickenCode() + " has already been separated from its mother");
            }

            if (chick.getStatus() == ChickenStatus.DEAD || chick.getStatus() == ChickenStatus.SOLD) {
                throw new ValidationException("Cannot separate chick " + chick.getChickenCode() + " because it is " + chick.getStatus());
            }

            if (chick.getDateOfBirth() == null) {
                throw new ValidationException("Chick " + chick.getChickenCode() + " has no birth date recorded");
            }

            // Calculate age and enforce farm-specific separation threshold (strictly server-side, no bypass)
            int sepDays = farmLifecycleRulesService.getChickSeparationDays(mother.getFarmId());
            long ageInDays = java.time.temporal.ChronoUnit.DAYS.between(chick.getDateOfBirth(), todayInIst);
            if (ageInDays < sepDays) {
                throw new ValidationException("These chicks have been with the mother for only " + ageInDays + " days. Separation becomes available from Day " + sepDays + ".");
            }

            if (request.getSeparationDate() != null) {
                if (request.getSeparationDate().isAfter(todayInIst)) {
                    throw new ValidationException("Separation date cannot be in the future");
                }
                long sepAge = java.time.temporal.ChronoUnit.DAYS.between(chick.getDateOfBirth(), request.getSeparationDate());
                if (sepAge < sepDays) {
                    throw new ValidationException("Separation date cannot be before Day " + sepDays);
                }
            }

            // Update chick status to SEPARATED
            chick.setChickStatus("SEPARATED");
            chick.setSeparationDate(request.getSeparationDate() != null ? request.getSeparationDate() : todayInIst);
            chick.setSeparationTime(java.time.LocalDateTime.now(IST_ZONE));
            chick.setSeparatedBy(currentUser != null ? currentUser : "System");

            Chicken savedChick = chickenRepository.save(chick);

            // Timeline Event for Chick
            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(savedChick)
                    .title("Chick Separated From Mother")
                    .description("Chick " + savedChick.getChickenCode() + " separated from mother hen " + mother.getChickenCode() + " on Day " + ageInDays + ".")
                    .eventType("CHICK_SEPARATED")
                    .createdBy(currentUser != null ? currentUser : "System")
                    .build();
            chickenTimelineRepository.save(event);

            separatedDTOs.add(ChickRegistrationDTOs.RegisteredChickDTO.builder()
                    .id(savedChick.getId())
                    .chickenCode(savedChick.getChickenCode())
                    .motherId(mother.getId())
                    .motherCode(mother.getChickenCode())
                    .motherName(mother.getName())
                    .breed(savedChick.getBreed())
                    .category(savedChick.getCategory())
                    .gender(savedChick.getGender())
                    .origin(savedChick.getOrigin() != null ? savedChick.getOrigin().name() : "FARM_BORN")
                    .dateOfBirth(savedChick.getDateOfBirth())
                    .healthStatus(savedChick.getHealthStatus())
                    .status(savedChick.getStatus())
                    .ageInDays((int) ageInDays)
                    .isEligibleForSeparation(true)
                    .chickStatus(savedChick.getChickStatus())
                    .separationDate(savedChick.getSeparationDate())
                    .separatedBy(savedChick.getSeparatedBy())
                    .qrCodeUrl("/flock.html?id=" + savedChick.getId())
                    .build());
        }

        // Count remaining chicks with mother
        long remainingCount = chickenRepository.findAll().stream()
                .filter(c -> c.getMotherId() != null && c.getMotherId().equals(mother.getId()))
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .filter(c -> c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                .filter(c -> !"SEPARATED".equalsIgnoreCase(c.getChickStatus()) && c.getSeparationDate() == null)
                .count();

        // Timeline Event for Mother Hen
        ChickenTimelineEvent motherEvent = ChickenTimelineEvent.builder()
                .chicken(mother)
                .title("Chicks Separated")
                .description("Separated " + separatedDTOs.size() + " chicks. Remaining chicks with hen: " + remainingCount + ".")
                .eventType("CHICKS_SEPARATED")
                .createdBy(currentUser != null ? currentUser : "System")
                .build();
        chickenTimelineRepository.save(motherEvent);

        if (remainingCount == 0) {
            mother.setLifecycleStage(HenLifecycleStage.AVAILABLE_FOR_PAIRING);
            mother.setStatus(ChickenStatus.ACTIVE);
            chickenRepository.save(mother);

            ChickenTimelineEvent readyEvent = ChickenTimelineEvent.builder()
                    .chicken(mother)
                    .title("Hen Ready for Pairing")
                    .description("All chicks from active brood have been separated. Hen " + mother.getChickenCode() + " is now ready and available for pairing again.")
                    .eventType("HEN_READY_FOR_PAIRING")
                    .createdBy(currentUser != null ? currentUser : "System")
                    .build();
            chickenTimelineRepository.save(readyEvent);

            poultryLifecycleService.syncHenLifecycleStage(mother.getId());
            log.info("Mother hen {} has 0 remaining chicks. Transitioned to AVAILABLE_FOR_PAIRING.", mother.getChickenCode());
        } else {
            // Partial separation: Mother remains in CHICK_GROWTH
            mother.setLifecycleStage(HenLifecycleStage.CHICK_GROWTH);
            chickenRepository.save(mother);
            poultryLifecycleService.syncHenLifecycleStage(mother.getId());
            log.info("Mother hen {} has {} remaining chicks. Remains in CHICK_GROWTH.", mother.getChickenCode(), remainingCount);
        }

        return ChickRegistrationDTOs.SeparateChicksResponse.builder()
                .motherId(mother.getId())
                .motherCode(mother.getChickenCode())
                .separatedCount(separatedDTOs.size())
                .remainingChicksWithHenCount((int) remainingCount)
                .separatedChicks(separatedDTOs)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ChickRegistrationDTOs.ChickWithHenSummaryDTO getOverallChicksWithHenStats() {
        LocalDate todayInIst = LocalDate.now(IST_ZONE);

        List<Chicken> allChicksWithHen = chickenRepository.findAll().stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .filter(c -> "WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()) || c.getChickStatus() == null)
                .toList();

        List<ChickRegistrationDTOs.RegisteredChickDTO> dtos = allChicksWithHen.stream().map(c -> {
            long ageInDays = c.getDateOfBirth() != null ? java.time.temporal.ChronoUnit.DAYS.between(c.getDateOfBirth(), todayInIst) : 0;
            Long cFarmId = c.getFarmId() != null ? c.getFarmId() : farmSecurityContext.resolveAuthorizedFarmId(null);
            int sepDays = farmLifecycleRulesService.getChickSeparationDays(cFarmId);
            boolean eligible = ageInDays >= sepDays;

            return ChickRegistrationDTOs.RegisteredChickDTO.builder()
                    .id(c.getId())
                    .chickenCode(c.getChickenCode())
                    .motherId(c.getMotherId())
                    .breed(c.getBreed())
                    .category(c.getCategory())
                    .gender(c.getGender())
                    .dateOfBirth(c.getDateOfBirth())
                    .healthStatus(c.getHealthStatus())
                    .status(c.getStatus())
                    .ageInDays((int) ageInDays)
                    .isEligibleForSeparation(eligible)
                    .chickStatus(eligible ? "READY_FOR_SEPARATION" : "WITH_MOTHER")
                    .build();
        }).toList();

        long readyCount = dtos.stream().filter(c -> Boolean.TRUE.equals(c.getIsEligibleForSeparation())).count();

        return ChickRegistrationDTOs.ChickWithHenSummaryDTO.builder()
                .totalChicksWithHen(dtos.size())
                .readyForSeparationCount((int) readyCount)
                .chicks(dtos)
                .build();
    }

    // ============================================================
    // MODULE 4 — CHICK GENDER IDENTIFICATION & PENDING WORKFLOW
    // ============================================================

    @Override
    @Transactional
    @CacheEvict(value = "chickens", allEntries = true)
    public ChickRegistrationDTOs.IdentifyChickGenderResponse identifyGender(ChickRegistrationDTOs.IdentifyChickGenderRequest request, String currentUser) {
        log.info("Processing gender identification for chick ID: {}, gender: {}, identifyLater: {}",
                request != null ? request.getChickId() : null,
                request != null ? request.getGender() : null,
                request != null ? request.getIdentifyLater() : null);

        if (request == null || request.getChickId() == null) {
            throw new ValidationException("Chick ID is required for gender identification");
        }

        Chicken chick = chickenRepository.findById(request.getChickId())
                .orElseThrow(() -> new NotFoundException("Chick not found with ID: " + request.getChickId()));

        LocalDate todayInIst = LocalDate.now(IST_ZONE);

        if (Boolean.TRUE.equals(request.getIdentifyLater())) {
            chick.setGenderStatus("PENDING");
            chick.setGender(Gender.UNKNOWN);
            Chicken saved = chickenRepository.save(chick);

            return ChickRegistrationDTOs.IdentifyChickGenderResponse.builder()
                    .chickId(saved.getId())
                    .chickenCode(saved.getChickenCode())
                    .gender(saved.getGender())
                    .genderStatus(saved.getGenderStatus())
                    .message("Gender identification marked as pending.")
                    .build();
        }

        if (request.getGender() == null || request.getGender() == Gender.UNKNOWN) {
            throw new ValidationException("Gender must be explicitly selected as MALE or FEMALE.");
        }

        // Duplicate submission protection: if already identified with exact same gender, return existing response
        if ("IDENTIFIED".equalsIgnoreCase(chick.getGenderStatus()) && chick.getGender() == request.getGender()) {
            log.info("Duplicate gender identification request for chick ID {} with gender {}", chick.getId(), chick.getGender());
            return ChickRegistrationDTOs.IdentifyChickGenderResponse.builder()
                    .chickId(chick.getId())
                    .chickenCode(chick.getChickenCode())
                    .gender(chick.getGender())
                    .genderStatus(chick.getGenderStatus())
                    .genderIdentifiedDate(chick.getGenderIdentifiedDate())
                    .genderIdentifiedBy(chick.getGenderIdentifiedBy())
                    .message("Chick gender is already identified as " + chick.getGender())
                    .build();
        }

        boolean isCorrection = "IDENTIFIED".equalsIgnoreCase(chick.getGenderStatus()) && chick.getGender() != request.getGender();

        if (isCorrection) {
            if (request.getReason() == null || request.getReason().trim().isEmpty()) {
                throw new ValidationException("Reason is required when correcting an already identified gender.");
            }

            // Record correction audit timeline event
            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(chick)
                    .title("Gender Corrected")
                    .description("Gender changed: " + chick.getGender() + " -> " + request.getGender() + ". Reason: " + request.getReason().trim())
                    .eventType("GENDER_CORRECTED")
                    .createdBy(currentUser != null ? currentUser : "System")
                    .build();
            chickenTimelineRepository.save(event);
        } else if (!"IDENTIFIED".equalsIgnoreCase(chick.getGenderStatus())) {
            // Initial gender identification timeline event
            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(chick)
                    .title("Gender Identified")
                    .description("Chick " + chick.getChickenCode() + " gender identified as " + request.getGender() + " by " + (currentUser != null ? currentUser : "System") + ".")
                    .eventType("GENDER_IDENTIFIED")
                    .createdBy(currentUser != null ? currentUser : "System")
                    .build();
            chickenTimelineRepository.save(event);
        }

        chick.setGender(request.getGender());
        chick.setGenderStatus("IDENTIFIED");
        chick.setGenderIdentifiedDate(todayInIst);
        chick.setGenderIdentifiedTime(java.time.LocalDateTime.now(IST_ZONE));
        chick.setGenderIdentifiedBy(currentUser != null ? currentUser : "System");

        Chicken saved = chickenRepository.save(chick);

        return ChickRegistrationDTOs.IdentifyChickGenderResponse.builder()
                .chickId(saved.getId())
                .chickenCode(saved.getChickenCode())
                .gender(saved.getGender())
                .genderStatus(saved.getGenderStatus())
                .genderIdentifiedDate(saved.getGenderIdentifiedDate())
                .genderIdentifiedBy(saved.getGenderIdentifiedBy())
                .message("Gender successfully identified as " + saved.getGender())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChickRegistrationDTOs.RegisteredChickDTO> getPendingGenderChicks() {
        log.info("Fetching all chicks pending gender identification");
        LocalDate todayInIst = LocalDate.now(IST_ZONE);

        return chickenRepository.findAll().stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK || "SEPARATED".equalsIgnoreCase(c.getChickStatus()))
                .filter(c -> "PENDING".equalsIgnoreCase(c.getGenderStatus()) || c.getGenderStatus() == null || c.getGender() == Gender.UNKNOWN)
                .map(c -> {
                    long ageInDays = c.getDateOfBirth() != null ? java.time.temporal.ChronoUnit.DAYS.between(c.getDateOfBirth(), todayInIst) : 0;
                    return ChickRegistrationDTOs.RegisteredChickDTO.builder()
                            .id(c.getId())
                            .chickenCode(c.getChickenCode())
                            .motherId(c.getMotherId())
                            .breed(c.getBreed())
                            .category(c.getCategory())
                            .gender(c.getGender())
                            .genderStatus("PENDING")
                            .dateOfBirth(c.getDateOfBirth())
                            .ageInDays((int) ageInDays)
                            .healthStatus(c.getHealthStatus())
                            .status(c.getStatus())
                            .chickStatus(c.getChickStatus())
                            .separationDate(c.getSeparationDate())
                            .separatedBy(c.getSeparatedBy())
                            .qrCodeUrl("/flock.html?id=" + c.getId())
                            .build();
                })
                .toList();
    }

    // ============================================================
    // MODULE 5 — CHICK TRANSFER & FOSTER HEN METHODS
    // ============================================================

    @Override
    @Transactional
    @CacheEvict(value = "chickens", allEntries = true)
    public ChickRegistrationDTOs.TransferChickResponse transferChicks(ChickRegistrationDTOs.TransferChickRequest request, String currentUser) {
        log.info("Processing chick transfer request to destination hen ID: {}, chick IDs: {}",
                request != null ? request.getDestinationHenId() : null,
                request != null ? request.getChickIds() : null);

        if (request == null || request.getDestinationHenId() == null || request.getChickIds() == null || request.getChickIds().isEmpty()) {
            throw new ValidationException("Destination Hen ID and at least one chick ID are required for transfer.");
        }

        if (request.getReason() == null || request.getReason().trim().isEmpty()) {
            throw new ValidationException("Reason for transfer is required.");
        }

        Chicken destinationHen = chickenRepository.findById(request.getDestinationHenId())
                .orElseThrow(() -> new NotFoundException("Destination Hen not found with ID: " + request.getDestinationHenId()));

        if (destinationHen.getStatus() == ChickenStatus.INACTIVE || destinationHen.getStatus() == ChickenStatus.DEAD || destinationHen.getStatus() == ChickenStatus.SOLD) {
            throw new ValidationException("Destination Hen is inactive, deceased, or sold and cannot accept chicks.");
        }

        if (destinationHen.getGender() != Gender.FEMALE) {
            throw new ValidationException("Destination chicken must be an adult hen (female).");
        }

        LocalDate todayInIst = LocalDate.now(IST_ZONE);
        java.time.LocalDateTime nowInIst = java.time.LocalDateTime.now(IST_ZONE);

        List<Chicken> requestedChicks = chickenRepository.findAllById(request.getChickIds());
        if (requestedChicks.size() != request.getChickIds().size()) {
            throw new NotFoundException("One or more requested chick IDs were not found.");
        }

        List<ChickRegistrationDTOs.RegisteredChickDTO> transferredDTOs = new ArrayList<>();

        for (Chicken chick : requestedChicks) {
            if (chick.getId().equals(destinationHen.getId())) {
                throw new ValidationException("Destination hen cannot be transferred to itself.");
            }

            boolean isSeparated = "SEPARATED".equalsIgnoreCase(chick.getChickStatus()) || "WITH_FOSTER_HEN".equalsIgnoreCase(chick.getChickStatus());
            if (!isSeparated) {
                throw new ValidationException("This chick must be separated from its mother before it can be transferred.");
            }

            if (destinationHen.getId().equals(chick.getCurrentFosterHenId())) {
                throw new ValidationException("Chick " + chick.getChickenCode() + " is already currently assigned to foster hen " + destinationHen.getChickenCode() + ".");
            }

            Long previousFosterId = chick.getCurrentFosterHenId() != null ? chick.getCurrentFosterHenId() : chick.getMotherId();
            Chicken previousHen = previousFosterId != null ? chickenRepository.findById(previousFosterId).orElse(null) : null;
            String prevHenCode = previousHen != null ? previousHen.getChickenCode() : (previousFosterId != null ? "CHK-" + previousFosterId : "None");

            chick.setCurrentFosterHenId(destinationHen.getId());
            chick.setChickStatus("WITH_FOSTER_HEN");
            chick.setTransferDate(todayInIst);
            chick.setTransferTime(nowInIst);
            chick.setTransferredBy(currentUser != null ? currentUser : "System");
            chick.setTransferReason(request.getReason().trim());

            Chicken savedChick = chickenRepository.save(chick);

            ChickenTimelineEvent event = ChickenTimelineEvent.builder()
                    .chicken(savedChick)
                    .title("Chick Transferred")
                    .description("Transferred from Hen " + prevHenCode + " to Foster Hen " + destinationHen.getChickenCode() + ". Reason: " + request.getReason().trim())
                    .eventType("CHICK_TRANSFERRED")
                    .createdBy(currentUser != null ? currentUser : "System")
                    .build();
            chickenTimelineRepository.save(event);

            transferredDTOs.add(ChickRegistrationDTOs.RegisteredChickDTO.builder()
                    .id(savedChick.getId())
                    .chickenCode(savedChick.getChickenCode())
                    .motherId(savedChick.getMotherId())
                    .breed(savedChick.getBreed())
                    .category(savedChick.getCategory())
                    .gender(savedChick.getGender())
                    .genderStatus(savedChick.getGenderStatus())
                    .chickStatus(savedChick.getChickStatus())
                    .dateOfBirth(savedChick.getDateOfBirth())
                    .separationDate(savedChick.getSeparationDate())
                    .currentFosterHenId(destinationHen.getId())
                    .currentFosterHenCode(destinationHen.getChickenCode())
                    .currentFosterHenName(destinationHen.getName())
                    .transferDate(savedChick.getTransferDate())
                    .transferredBy(savedChick.getTransferredBy())
                    .transferReason(savedChick.getTransferReason())
                    .qrCodeUrl("/flock.html?id=" + savedChick.getId())
                    .build());
        }

        ChickenTimelineEvent destinationHenEvent = ChickenTimelineEvent.builder()
                .chicken(destinationHen)
                .title("Chicks Fostered")
                .description("Accepted " + transferredDTOs.size() + " transferred chick(s). Reason: " + request.getReason().trim())
                .eventType("CHICKS_FOSTERED")
                .createdBy(currentUser != null ? currentUser : "System")
                .build();
        chickenTimelineRepository.save(destinationHenEvent);

        long destinationHenChicksCount = chickenRepository.findAll().stream()
                .filter(c -> (c.getCurrentFosterHenId() != null && c.getCurrentFosterHenId().equals(destinationHen.getId()))
                        || (c.getMotherId() != null && c.getMotherId().equals(destinationHen.getId()) && c.getCurrentFosterHenId() == null && ("WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()) || c.getChickStatus() == null)))
                .count();

        return ChickRegistrationDTOs.TransferChickResponse.builder()
                .destinationHenId(destinationHen.getId())
                .destinationHenCode(destinationHen.getChickenCode())
                .destinationHenName(destinationHen.getName())
                .transferredCount(transferredDTOs.size())
                .newChicksWithHenCount((int) destinationHenChicksCount)
                .transferredChicks(transferredDTOs)
                .message("Successfully transferred " + transferredDTOs.size() + " chick(s) to Foster Hen " + destinationHen.getChickenCode())
                .build();
    }
}
