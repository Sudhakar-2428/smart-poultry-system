package com.poultry.backend.service.impl;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.mapper.ChickGrowthMapper;
import com.poultry.backend.mapper.ChickenMapper;
import com.poultry.backend.repository.ChickGrowthRecordRepository;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.service.ChickGrowthService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChickGrowthServiceImpl implements ChickGrowthService {

    private final ChickGrowthRecordRepository growthRecordRepository;
    private final ChickenRepository chickenRepository;
    private final com.poultry.backend.repository.ChickenTimelineRepository chickenTimelineRepository;
    private final ChickGrowthMapper growthMapper;
    private final ChickenMapper chickenMapper;
    private final com.poultry.backend.security.FarmSecurityContext farmSecurityContext;
    private final com.poultry.backend.service.FarmLifecycleRulesService farmLifecycleRulesService;

    @Override
    @Transactional
    public ChickGrowthResponse createGrowthRecord(ChickGrowthRequest request) {
        log.info("Recording chick growth. Chicken ID: {}, Date: {}", request.getChickenId(), request.getGrowthDate());

        Chicken chicken = chickenRepository.findById(request.getChickenId())
                .orElseThrow(() -> new NotFoundException("Chicken not found with ID: " + request.getChickenId()));

        // Enforce validations
        if (chicken.getCategory() != ChickenCategory.CHICK) {
            throw new ValidationException("Only chickens with Category = CHICK may have growth records.");
        }
        if (chicken.getStatus() != ChickenStatus.BROODER && chicken.getStatus() != ChickenStatus.GROWING) {
            throw new ValidationException("Only chickens with Status = BROODER or GROWING may have growth records.");
        }
        if (request.getGrowthDate().isAfter(LocalDate.now())) {
            throw new ValidationException("Growth dates cannot be in the future.");
        }
        if (request.getWeight() <= 0) {
            throw new ValidationException("Weight must be greater than zero.");
        }
        if (growthRecordRepository.existsByChickenIdAndGrowthDate(request.getChickenId(), request.getGrowthDate())) {
            throw new DuplicateRecordException("Only one growth record is allowed per chick per day.");
        }

        int ageInDays = (int) ChronoUnit.DAYS.between(chicken.getDateOfBirth(), request.getGrowthDate());
        if (ageInDays < 0) {
            throw new ValidationException("Growth date cannot be before the chicken's date of birth.");
        }

        ChickGrowthRecord record = growthMapper.toEntity(request);
        record.setChicken(chicken);
        record.setAgeInDays(ageInDays);
        record.setGender(chicken.getGender());
        record.setSaleEligibility(chicken.getSaleEligibility() != null ? chicken.getSaleEligibility() : SaleEligibility.AVAILABLE_FOR_SALE);
        record.setSaleEligibilityReason(chicken.getSaleEligibilityReason());

        ChickGrowthRecord saved = growthRecordRepository.save(record);

        // Sync chicken current weight
        chicken.setWeight(request.getWeight());
        chickenRepository.save(chicken);

        log.info("AUDIT: Growth Record Created. ID: {}, Chicken Code: {}, Stage: {}",
                saved.getId(), chicken.getChickenCode(), saved.getGrowthStage());

        return growthMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ChickGrowthResponse getGrowthRecordById(Long id) {
        log.info("Retrieving growth record ID: {}", id);
        ChickGrowthRecord record = growthRecordRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Growth record not found with ID: " + id));
        return growthMapper.toResponse(record);
    }

    @Override
    @Transactional
    public ChickGrowthResponse updateGrowthRecord(Long id, ChickGrowthRequest request) {
        log.info("Updating growth record ID: {}", id);

        ChickGrowthRecord record = growthRecordRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Growth record not found with ID: " + id));

        Chicken chicken = record.getChicken();

        if (chicken.getStatus() == ChickenStatus.SOLD || chicken.getStatus() == ChickenStatus.DEAD) {
            throw new ValidationException("Cannot update growth records for a sold or deceased chicken.");
        }

        if (request.getGrowthDate().isAfter(LocalDate.now())) {
            throw new ValidationException("Growth dates cannot be in the future.");
        }
        if (request.getWeight() <= 0) {
            throw new ValidationException("Weight must be greater than zero.");
        }
        if (growthRecordRepository.existsByChickenIdAndGrowthDateAndIdNot(chicken.getId(), request.getGrowthDate(), id)) {
            throw new DuplicateRecordException("Only one growth record is allowed per chick per day.");
        }

        int ageInDays = (int) ChronoUnit.DAYS.between(chicken.getDateOfBirth(), request.getGrowthDate());
        if (ageInDays < 0) {
            throw new ValidationException("Growth date cannot be before the chicken's date of birth.");
        }

        record.setGrowthDate(request.getGrowthDate());
        record.setWeight(request.getWeight());
        record.setHeight(request.getHeight());
        record.setHealthStatus(request.getHealthStatus());
        record.setGrowthStage(request.getGrowthStage());
        record.setRemarks(request.getRemarks());
        record.setAgeInDays(ageInDays);

        ChickGrowthRecord updated = growthRecordRepository.save(record);

        // Sync chicken current weight
        chicken.setWeight(request.getWeight());
        chickenRepository.save(chicken);

        log.info("AUDIT: Growth Record Updated. ID: {}, Chicken Code: {}, Stage: {}",
                id, chicken.getChickenCode(), updated.getGrowthStage());

        return growthMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public void deleteGrowthRecord(Long id) {
        log.info("Deleting growth record ID: {}", id);
        ChickGrowthRecord record = growthRecordRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Growth record not found with ID: " + id));

        growthRecordRepository.delete(record);
        log.info("AUDIT: Growth Record Deleted. ID: {}, Chicken Code: {}", id, record.getChicken().getChickenCode());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ChickGrowthResponse> searchGrowthRecords(
            GrowthStage growthStage,
            Gender gender,
            HealthStatus healthStatus,
            Integer minAge,
            Integer maxAge,
            Double minWeight,
            Double maxWeight,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        log.info("Searching growth records with filters");

        Long farmId = farmSecurityContext.resolveAuthorizedFarmId(null);
        Specification<ChickGrowthRecord> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (farmId != null) {
                predicates.add(cb.equal(root.get("chicken").get("farmId"), farmId));
            }

            if (growthStage != null) {
                predicates.add(cb.equal(root.get("growthStage"), growthStage));
            }
            if (gender != null) {
                predicates.add(cb.equal(root.get("gender"), gender));
            }
            if (healthStatus != null) {
                predicates.add(cb.equal(root.get("healthStatus"), healthStatus));
            }
            if (minAge != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("ageInDays"), minAge));
            }
            if (maxAge != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("ageInDays"), maxAge));
            }
            if (minWeight != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("weight"), minWeight));
            }
            if (maxWeight != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("weight"), maxWeight));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("growthDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("growthDate"), endDate));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return growthRecordRepository.findAll(spec, pageable).map(growthMapper::toResponse);
    }

    @Override
    @Transactional
    public ChickenResponse updateChickenGender(Long id, GenderUpdateRequest request) {
        log.info("Updating chicken gender for ID: {} to {}", id, request.getGender());

        Chicken chicken = chickenRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Chicken not found with ID: " + id));

        // Business Rule: Gender cannot be changed after the bird reaches ADULT status unless performed by an ADMIN.
        if (chicken.getStatus() == ChickenStatus.ACTIVE || chicken.getCategory() != ChickenCategory.CHICK) {
            boolean isAdmin = false;
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null) {
                isAdmin = auth.getAuthorities().stream()
                        .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
            }
            if (!isAdmin) {
                throw new ValidationException("Gender cannot be changed after the bird reaches ADULT status unless performed by an ADMIN.");
            }
        }

        Gender oldGender = chicken.getGender();
        chicken.setGender(request.getGender());
        Chicken saved = chickenRepository.save(chicken);

        log.info("AUDIT: Gender Identified. ID: {}, old gender: {}, new gender: {}",
                id, oldGender, request.getGender());

        return chickenMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ChickenResponse completeAdultTransition(Long id, AdultTransitionRequest request) {
        log.info("Completing adult transition for Chicken ID: {} to Category: {}", id, request.getCategory());

        Chicken chicken = chickenRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Chicken not found with ID: " + id));

        if (chicken.getCategory() != ChickenCategory.CHICK) {
            throw new ValidationException("Chicken is not in CHICK category.");
        }

        // Validate adult transition age against farm-scoped lifecycle rules
        int adultTransitionDays = farmLifecycleRulesService.getAdultTransitionDays(chicken.getFarmId());
        long ageInDays = chicken.getDateOfBirth() != null ?
                Math.max(0, ChronoUnit.DAYS.between(chicken.getDateOfBirth(), LocalDate.now(IST_ZONE))) : 0;
        if (ageInDays < adultTransitionDays) {
            throw new ValidationException("Chicken " + chicken.getChickenCode() + " is only " + ageInDays + 
                    " days old. Adult transition becomes eligible at Day " + adultTransitionDays + ".");
        }

        ChickenCategory oldCategory = chicken.getCategory();
        ChickenStatus oldStatus = chicken.getStatus();

        // Perform category transformation
        if (request.getCategory() != ChickenCategory.BROILER &&
            request.getCategory() != ChickenCategory.LAYER &&
            request.getCategory() != ChickenCategory.BREEDER &&
            request.getCategory() != ChickenCategory.ROOSTER &&
            request.getCategory() != ChickenCategory.COUNTRY_CHICKEN) {
            throw new ValidationException("Invalid transition category. Permitted: BROILER, LAYER, BREEDER, ROOSTER, COUNTRY_CHICKEN.");
        }

        chicken.setCategory(request.getCategory());
        chicken.setStatus(ChickenStatus.ACTIVE);
        chicken.setChickStatus("ADULT");
        chicken.setMotherId(null);
        chicken.setCurrentFosterHenId(null);
        if (request.getRemarks() != null && !request.getRemarks().trim().isEmpty()) {
            chicken.setRemarks(chicken.getRemarks() == null ? request.getRemarks() : chicken.getRemarks() + " | " + request.getRemarks());
        }

        Chicken saved = chickenRepository.save(chicken);

        if (chickenTimelineRepository != null) {
            chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                    .chicken(saved)
                    .title("Adult Transition Completed")
                    .eventType("TRANSITION_TO_ADULT")
                    .description("Transitioned to adult " + request.getCategory())
                    .timestamp(java.time.LocalDateTime.now())
                    .build());
        }

        log.info("AUDIT: Adult Transition Completed. Chicken Code: {}, from [{} - {}] to [{} - {}]",
                chicken.getChickenCode(), oldCategory, oldStatus, saved.getCategory(), saved.getStatus());

        return chickenMapper.toResponse(saved);
    }

    private static final java.time.ZoneId IST_ZONE = java.time.ZoneId.of("Asia/Kolkata");

    @Override
    @Transactional(readOnly = true)
    public ChickGrowthDTOs.ChickGrowthOverviewResponse getChickGrowthOverview() {
        log.info("Generating Chick Growth & Brooding Overview in timezone {}", IST_ZONE);

        LocalDate todayIST = LocalDate.now(IST_ZONE);

        Long currentFarmId = farmSecurityContext.resolveAuthorizedFarmId(null);
        int chickGrowthDays = farmLifecycleRulesService.getChickGrowthDays(currentFarmId);
        int chickSeparationDays = farmLifecycleRulesService.getChickSeparationDays(currentFarmId);
        int genderIdDays = farmLifecycleRulesService.getGenderIdentificationDays(currentFarmId);

        List<Chicken> allChickens = currentFarmId != null ? chickenRepository.findByFarmId(currentFarmId) : chickenRepository.findAll();
        java.util.Map<Long, Chicken> chickenMap = allChickens.stream()
                .filter(c -> c.getId() != null)
                .collect(java.util.stream.Collectors.toMap(Chicken::getId, c -> c, (a, b) -> a));

        // Filter active/growing chicks
        List<Chicken> chicks = allChickens.stream()
                .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                .filter(c -> c.getStatus() != ChickenStatus.DEAD && c.getStatus() != ChickenStatus.SOLD)
                .sorted(java.util.Comparator.comparing(Chicken::getId).reversed())
                .toList();

        long totalChicks = chicks.size();
        long chicksWithHen = 0;
        long totalGrowing = 0;
        long age0To30 = 0;
        long age30To60 = 0;
        long age60To90 = 0;
        long age90To120 = 0;
        long readyForGenderId = 0;

        List<ChickGrowthDTOs.GrowingChickDTO> growingChickDTOs = new ArrayList<>();

        for (Chicken chick : chicks) {
            long ageInDays = chick.getDateOfBirth() != null ?
                    Math.max(0, ChronoUnit.DAYS.between(chick.getDateOfBirth(), todayIST)) : 0;

            // Metric categorizations
            if (ageInDays <= 30) {
                age0To30++;
            } else if (ageInDays <= 60) {
                age30To60++;
            } else if (ageInDays <= 90) {
                age60To90++;
            } else if (ageInDays <= chickGrowthDays) {
                age90To120++;
            }

            if (chick.getStatus() == ChickenStatus.ACTIVE || chick.getStatus() == ChickenStatus.GROWING || chick.getStatus() == ChickenStatus.BROODER) {
                totalGrowing++;
            }

            boolean isSeparated = "SEPARATED".equalsIgnoreCase(chick.getChickStatus()) || chick.getSeparationDate() != null;
            boolean isTransferred = chick.getCurrentFosterHenId() != null || "WITH_FOSTER_HEN".equalsIgnoreCase(chick.getChickStatus());
            boolean isWithMother = !isSeparated && !isTransferred;
            if (isWithMother) {
                chicksWithHen++;
            }

            int chickSep = chick.getFarmId() != null ? farmLifecycleRulesService.getChickSeparationDays(chick.getFarmId()) : chickSeparationDays;
            int chickGender = chick.getFarmId() != null ? farmLifecycleRulesService.getGenderIdentificationDays(chick.getFarmId()) : genderIdDays;

            boolean isReadyForSeparation = isWithMother && ageInDays >= chickSep;
            boolean isPendingGender = "PENDING".equalsIgnoreCase(chick.getGenderStatus()) || chick.getGender() == Gender.UNKNOWN;

            // Ready for gender ID: pending gender and separated (or reached configured gender ID age)
            boolean isReadyForGender = isPendingGender && (isSeparated || ageInDays >= chickGender);
            if (isReadyForGender) {
                readyForGenderId++;
            }

            boolean hasMaturityIndication = (ageInDays >= 70 && ageInDays <= 90);
            String maturityText = hasMaturityIndication ? "Advanced Growing / Maturity Preparation" : null;

            // Lookup mother
            Chicken mother = chick.getMotherId() != null ? chickenMap.get(chick.getMotherId()) : null;
            // Lookup father
            Chicken father = chick.getFatherId() != null ? chickenMap.get(chick.getFatherId()) : null;
            // Lookup foster hen
            Chicken foster = chick.getCurrentFosterHenId() != null ? chickenMap.get(chick.getCurrentFosterHenId()) : null;

            String hatchBatchCode = chick.getEggBatchId() != null ? ("EB-" + chick.getEggBatchId()) : (chick.getHatchResultId() != null ? ("HATCH-" + chick.getHatchResultId()) : "NAT-BROOD");

            ChickGrowthDTOs.GrowingChickDTO dto = ChickGrowthDTOs.GrowingChickDTO.builder()
                    .id(chick.getId())
                    .chickenCode(chick.getChickenCode())
                    .name(chick.getName())
                    .motherId(chick.getMotherId())
                    .motherCode(mother != null ? mother.getChickenCode() : (chick.getMotherId() != null ? "CHK-" + chick.getMotherId() : "N/A"))
                    .motherName(mother != null ? mother.getName() : null)
                    .fatherId(chick.getFatherId())
                    .fatherCode(father != null ? father.getChickenCode() : null)
                    .fatherName(father != null ? father.getName() : null)
                    .eggBatchId(chick.getEggBatchId())
                    .hatchBatchCode(hatchBatchCode)
                    .dateOfBirth(chick.getDateOfBirth())
                    .ageInDays(ageInDays)
                    .breed(chick.getBreed() != null ? chick.getBreed().name() : "COUNTRY_CHICKEN")
                    .gender(chick.getGender() != null ? chick.getGender().name() : "UNKNOWN")
                    .genderStatus(chick.getGenderStatus() != null ? chick.getGenderStatus() : (chick.getGender() != Gender.UNKNOWN ? "IDENTIFIED" : "PENDING"))
                    .chickStatus(isSeparated ? "SEPARATED" : (isTransferred ? "WITH_FOSTER_HEN" : "WITH_MOTHER"))
                    .currentFosterHenId(chick.getCurrentFosterHenId())
                    .currentFosterHenCode(foster != null ? foster.getChickenCode() : null)
                    .currentFosterHenName(foster != null ? foster.getName() : null)
                    .isSeparated(isSeparated)
                    .separationDate(chick.getSeparationDate())
                    .separationTime(chick.getSeparationTime() != null ? chick.getSeparationTime().toString() : null)
                    .separatedBy(chick.getSeparatedBy())
                    .transferDate(chick.getTransferDate())
                    .transferTime(chick.getTransferTime() != null ? chick.getTransferTime().toString() : null)
                    .transferReason(chick.getTransferReason())
                    .transferredBy(chick.getTransferredBy())
                    .healthStatus(chick.getHealthStatus() != null ? chick.getHealthStatus().name() : "HEALTHY")
                    .weight(chick.getWeight())
                    .status(chick.getStatus() != null ? chick.getStatus().name() : "GROWING")
                    .remarks(chick.getRemarks())
                    .isReadyForSeparation(isReadyForSeparation)
                    .isReadyForGenderId(isReadyForGender)
                    .hasMaturityIndication(hasMaturityIndication)
                    .maturityIndicationText(maturityText)
                    .build();

            growingChickDTOs.add(dto);
        }

        // Group by motherId
        java.util.Map<Long, List<ChickGrowthDTOs.GrowingChickDTO>> groupedByMother = growingChickDTOs.stream()
                .collect(java.util.stream.Collectors.groupingBy(c -> c.getMotherId() != null ? c.getMotherId() : -1L));

        List<ChickGrowthDTOs.MotherHenGroupDTO> motherGroups = new ArrayList<>();
        for (java.util.Map.Entry<Long, List<ChickGrowthDTOs.GrowingChickDTO>> entry : groupedByMother.entrySet()) {
            Long motherId = entry.getKey();
            List<ChickGrowthDTOs.GrowingChickDTO> motherChicks = entry.getValue();

            Chicken mother = motherId > 0 ? chickenMap.get(motherId) : null;
            String henCode = mother != null ? mother.getChickenCode() : (motherId > 0 ? "CHK-" + motherId : "UNKNOWN");
            String henName = mother != null ? mother.getName() : (motherId > 0 ? "Mother Hen " + motherId : "Unassigned Mother");
            String breed = mother != null && mother.getBreed() != null ? mother.getBreed().name() : "COUNTRY_CHICKEN";

            int totalMotherChicks = motherChicks.size();
            int withHenCount = (int) motherChicks.stream().filter(c -> !Boolean.TRUE.equals(c.getIsSeparated()) && !"SEPARATED".equalsIgnoreCase(c.getChickStatus()) && c.getCurrentFosterHenId() == null).count();
            int sepCount = (int) motherChicks.stream().filter(c -> Boolean.TRUE.equals(c.getIsSeparated()) || "SEPARATED".equalsIgnoreCase(c.getChickStatus())).count();
            int transferredCount = (int) motherChicks.stream().filter(c -> c.getCurrentFosterHenId() != null || c.getTransferDate() != null || "WITH_FOSTER_HEN".equalsIgnoreCase(c.getChickStatus())).count();
            int genderPendingCount = (int) motherChicks.stream().filter(c -> "PENDING".equalsIgnoreCase(c.getGenderStatus()) || "UNKNOWN".equalsIgnoreCase(c.getGender())).count();
            int genderIdentifiedCount = (int) motherChicks.stream().filter(c -> !"PENDING".equalsIgnoreCase(c.getGenderStatus()) && !"UNKNOWN".equalsIgnoreCase(c.getGender())).count();

            motherGroups.add(ChickGrowthDTOs.MotherHenGroupDTO.builder()
                    .henId(motherId > 0 ? motherId : null)
                    .henCode(henCode)
                    .henName(henName)
                    .breed(breed)
                    .totalChicks(totalMotherChicks)
                    .chicksWithHen(withHenCount)
                    .separatedChicks(sepCount)
                    .transferredChicks(transferredCount)
                    .genderPending(genderPendingCount)
                    .genderIdentified(genderIdentifiedCount)
                    .chicks(motherChicks)
                    .build());
        }

        // Keep only active broods (mothers raising chicks with them) and sort by henCode
        motherGroups = motherGroups.stream()
                .filter(g -> g.getChicksWithHen() > 0)
                .sorted(java.util.Comparator.comparing(ChickGrowthDTOs.MotherHenGroupDTO::getHenCode))
                .toList();

        ChickGrowthDTOs.ChickGrowthDashboardStats stats = ChickGrowthDTOs.ChickGrowthDashboardStats.builder()
                .totalChicks(totalChicks)
                .chicksWithHen(chicksWithHen)
                .totalGrowing(totalGrowing)
                .age0To30Days(age0To30)
                .age30To60Days(age30To60)
                .age60To90Days(age60To90)
                .age90To120Days(age90To120)
                .readyForGenderId(readyForGenderId)
                .build();

        return ChickGrowthDTOs.ChickGrowthOverviewResponse.builder()
                .stats(stats)
                .motherGroups(motherGroups)
                .allGrowingChicks(growingChickDTOs)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ChickGrowthDTOs.MotherHenGroupDTO getChicksForMotherHen(Long motherId) {
        log.info("Fetching chicks for mother hen ID: {}", motherId);
        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = getChickGrowthOverview();
        return overview.getMotherGroups().stream()
                .filter(g -> g.getHenId() != null && g.getHenId().equals(motherId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No brood found for mother hen ID: " + motherId));
    }
}
