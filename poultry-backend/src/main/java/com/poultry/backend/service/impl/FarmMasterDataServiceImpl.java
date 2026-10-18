package com.poultry.backend.service.impl;

import com.poultry.backend.dto.MasterDataDTOs.CreateMasterDataRequest;
import com.poultry.backend.dto.MasterDataDTOs.MasterDataResponse;
import com.poultry.backend.dto.MasterDataDTOs.UpdateMasterDataRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.EmailService;
import com.poultry.backend.service.FarmMasterDataService;
import com.poultry.backend.service.FarmSyncEventBroker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmMasterDataServiceImpl implements FarmMasterDataService {

    private final FarmMasterDataRepository masterDataRepository;
    private final FarmRepository farmRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final ConfigurationAuditLogRepository auditLogRepository;
    private final EmailService emailService;
    private final FarmSyncEventBroker syncEventBroker;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    private boolean isUserAuthorizedForMasterData(Long farmId, CustomUserDetails userDetails) {
        if (userDetails == null || userDetails.getUser() == null) {
            return false;
        }
        User user = userDetails.getUser();
        if (user.getRole() == Role.SUPER_ADMIN) {
            return true;
        }

        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        return memberships.stream().anyMatch(m ->
                m.getFarm() != null && m.getFarm().getId().equals(farmId)
                        && m.getStatus() == MembershipStatus.APPROVED
                        && (m.getRole() == FarmRole.PRIMARY_OWNER
                        || m.getRole() == FarmRole.CO_OWNER
                        || Boolean.TRUE.equals(m.getCanManageMasterData())));
    }

    private boolean isPrimaryOwner(Long farmId, CustomUserDetails userDetails) {
        if (userDetails == null || userDetails.getUser() == null) return false;
        User user = userDetails.getUser();
        if (user.getRole() == Role.SUPER_ADMIN) return true;

        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        return memberships.stream().anyMatch(m ->
                m.getFarm() != null && m.getFarm().getId().equals(farmId)
                        && m.getStatus() == MembershipStatus.APPROVED
                        && (m.getRole() == FarmRole.PRIMARY_OWNER || m.getRole() == FarmRole.CO_OWNER));
    }

    private void notifyOwnerIfManagerAction(Long farmId, CustomUserDetails actor, String actionText, FarmMasterData item) {
        if (isPrimaryOwner(farmId, actor)) {
            return; // Owner performed the change; no need to notify themselves
        }

        FarmMember ownerMember = farmMemberRepository.findByFarmId(farmId).stream()
                .filter(m -> m.getRole() == FarmRole.PRIMARY_OWNER && m.getStatus() == MembershipStatus.APPROVED)
                .findFirst()
                .orElse(null);

        if (ownerMember == null || ownerMember.getUser() == null) {
            return;
        }

        String actorName = (actor != null && actor.getUser() != null) ? actor.getUser().getFullName() : "Farm Manager";
        String catName = formatCategoryName(item.getCategory());
        String parentStr = item.getParentCategory() != null && !item.getParentCategory().isBlank()
                ? ", under " + item.getParentCategory() : "";

        String title = "Master Data Updated";
        String message = String.format("Farm Manager %s %s a %s: %s%s.",
                actorName, actionText, catName, item.getName(), parentStr);

        try {
            Notification notification = Notification.builder()
                    .title(title)
                    .message(message)
                    .notificationType(NotificationType.SYSTEM)
                    .sourceModule(SourceModule.SYSTEM)
                    .severity(Severity.INFO)
                    .recipientRole(RecipientRole.ADMIN)
                    .farmId(farmId)
                    .referenceType("MASTER_DATA")
                    .referenceId(item.getId())
                    .isRead(false)
                    .build();
            notificationRepository.save(notification);
        } catch (Exception ex) {
            log.warn("Could not save notification for owner: {}", ex.getMessage());
        }

        // Email delivery if configured
        try {
            if (ownerMember.getUser().getEmail() != null) {
                emailService.sendEscalationEmail(
                        ownerMember.getUser().getEmail(),
                        "SmartPoultry: " + title,
                        message + "\n\nReview Master-Data Lists at: " + frontendUrl + "/settings.html#masterdata"
                );
            }
        } catch (Exception ex) {
            log.warn("Could not dispatch email notification to primary owner: {}", ex.getMessage());
        }
    }

    private String formatCategoryName(MasterDataCategory cat) {
        if (cat == null) return "record";
        switch (cat) {
            case BREED: return "chicken breed";
            case FEED_TYPE: return "feed type";
            case PAYMENT_METHOD: return "payment method";
            case EXPENSE_CATEGORY: return "expense category";
            case INCOME_CATEGORY: return "income category";
            case HEALTH_VACCINE: return "vaccine / medicine";
            case EGG_GRADE: return "egg grade";
            case UNIT_OF_MEASUREMENT: return "unit of measurement";
            case CUSTOMER_CATEGORY: return "customer category";
            case SUPPLIER_CATEGORY: return "supplier category";
            case INVENTORY_CATEGORY: return "inventory category";
            default: return "reference item";
        }
    }

    @Override
    @Transactional
    public List<MasterDataResponse> getAllMasterData(Long farmId, Boolean activeOnly) {
        seedDefaultsIfEmpty(farmId);
        List<FarmMasterData> list;
        if (Boolean.TRUE.equals(activeOnly)) {
            list = masterDataRepository.findByFarmIdAndStatusOrderByCategoryAscSortOrderAscNameAsc(farmId, MasterDataStatus.ACTIVE);
        } else {
            list = masterDataRepository.findByFarmId(farmId);
        }
        return list.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public List<MasterDataResponse> getMasterDataByCategory(Long farmId, MasterDataCategory category, Boolean activeOnly) {
        seedDefaultsIfEmpty(farmId);
        List<FarmMasterData> list;
        if (Boolean.TRUE.equals(activeOnly)) {
            list = masterDataRepository.findByFarmIdAndCategoryAndStatusOrderBySortOrderAscNameAsc(
                    farmId, category, MasterDataStatus.ACTIVE
            );
        } else {
            list = masterDataRepository.findByFarmIdAndCategoryOrderBySortOrderAscNameAsc(farmId, category);
        }
        return list.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public MasterDataResponse getMasterDataById(Long farmId, Long id) {
        FarmMasterData item = masterDataRepository.findById(id)
                .filter(m -> m.getFarmId().equals(farmId))
                .orElseThrow(() -> new NotFoundException("Master data entry not found with ID: " + id));
        return toResponse(item);
    }

    @Override
    @Transactional
    public MasterDataResponse createMasterData(Long farmId, CreateMasterDataRequest request, CustomUserDetails user) {
        if (!isUserAuthorizedForMasterData(farmId, user)) {
            throw new AccessDeniedException("Access Denied: You do not have permission to manage Master-Data Lists on this farm.");
        }

        String trimmedName = request.getName().trim();
        if (masterDataRepository.existsByFarmIdAndCategoryAndNameIgnoreCase(farmId, request.getCategory(), trimmedName)) {
            throw new DuplicateRecordException("An entry with name '" + trimmedName + "' already exists in " + request.getCategory());
        }

        String username = user != null ? user.getUsername() : "SYSTEM";
        String actorName = (user != null && user.getUser() != null) ? user.getUser().getFullName() : username;
        boolean owner = isPrimaryOwner(farmId, user);

        FarmMasterData entity = FarmMasterData.builder()
                .farmId(farmId)
                .category(request.getCategory())
                .parentCategory(request.getParentCategory() != null ? request.getParentCategory().trim() : null)
                .name(trimmedName)
                .code(request.getCode() != null ? request.getCode().trim().toUpperCase() : generateCode(trimmedName))
                .description(request.getDescription())
                .unit(request.getUnit() != null ? request.getUnit().trim() : null)
                .status(MasterDataStatus.ACTIVE)
                .isSystem(false)
                .sortOrder(request.getSortOrder() != null ? request.getSortOrder() : 0)
                .createdBy(username)
                .updatedBy(username)
                .build();

        FarmMasterData saved = masterDataRepository.save(entity);

        // Audit Log
        ConfigurationAuditLog auditLog = ConfigurationAuditLog.builder()
                .farmId(farmId)
                .actorId(user != null && user.getUser() != null ? user.getUser().getId() : null)
                .actorName(actorName)
                .actorRole(owner ? "PRIMARY_OWNER" : "FARM_MANAGER")
                .permissionUsed(owner ? "PRIMARY_OWNER" : "MANAGE_MASTER_DATA")
                .operationType("CREATE")
                .entityType("MASTER_DATA")
                .entityName(saved.getName())
                .category(saved.getCategory().name())
                .previousValue(null)
                .newValue(saved.getName() + (saved.getParentCategory() != null ? " (" + saved.getParentCategory() + ")" : ""))
                .details(String.format("Added master data item '%s' in %s", saved.getName(), saved.getCategory()))
                .build();
        auditLogRepository.save(auditLog);

        notifyOwnerIfManagerAction(farmId, user, "added", saved);

        // Real-time synchronization event
        syncEventBroker.publishEvent(farmId, "MASTER_DATA_UPDATED", toResponse(saved));

        return toResponse(saved);
    }

    @Override
    @Transactional
    public MasterDataResponse updateMasterData(Long farmId, Long id, UpdateMasterDataRequest request, CustomUserDetails user) {
        if (!isUserAuthorizedForMasterData(farmId, user)) {
            throw new AccessDeniedException("Access Denied: You do not have permission to manage Master-Data Lists on this farm.");
        }

        FarmMasterData existing = masterDataRepository.findById(id)
                .filter(m -> m.getFarmId().equals(farmId))
                .orElseThrow(() -> new NotFoundException("Master data entry not found with ID: " + id));

        String trimmedName = request.getName().trim();
        if (masterDataRepository.existsByFarmIdAndCategoryAndNameIgnoreCaseAndIdNot(farmId, existing.getCategory(), trimmedName, id)) {
            throw new DuplicateRecordException("An entry with name '" + trimmedName + "' already exists in " + existing.getCategory());
        }

        String username = user != null ? user.getUsername() : "SYSTEM";
        String actorName = (user != null && user.getUser() != null) ? user.getUser().getFullName() : username;
        boolean owner = isPrimaryOwner(farmId, user);

        String prevVal = String.format("name='%s', parent='%s', status=%s",
                existing.getName(), existing.getParentCategory(), existing.getStatus());

        existing.setName(trimmedName);
        if (request.getParentCategory() != null) existing.setParentCategory(request.getParentCategory().trim());
        if (request.getCode() != null) existing.setCode(request.getCode().trim().toUpperCase());
        if (request.getDescription() != null) existing.setDescription(request.getDescription());
        if (request.getUnit() != null) existing.setUnit(request.getUnit().trim());
        if (request.getSortOrder() != null) existing.setSortOrder(request.getSortOrder());
        if (request.getStatus() != null) existing.setStatus(request.getStatus());
        existing.setUpdatedBy(username);

        FarmMasterData saved = masterDataRepository.save(existing);

        String newVal = String.format("name='%s', parent='%s', status=%s",
                saved.getName(), saved.getParentCategory(), saved.getStatus());

        ConfigurationAuditLog auditLog = ConfigurationAuditLog.builder()
                .farmId(farmId)
                .actorId(user != null && user.getUser() != null ? user.getUser().getId() : null)
                .actorName(actorName)
                .actorRole(owner ? "PRIMARY_OWNER" : "FARM_MANAGER")
                .permissionUsed(owner ? "PRIMARY_OWNER" : "MANAGE_MASTER_DATA")
                .operationType("UPDATE")
                .entityType("MASTER_DATA")
                .entityName(saved.getName())
                .category(saved.getCategory().name())
                .previousValue(prevVal)
                .newValue(newVal)
                .details(String.format("Updated master data item '%s' in %s", saved.getName(), saved.getCategory()))
                .build();
        auditLogRepository.save(auditLog);

        notifyOwnerIfManagerAction(farmId, user, "updated", saved);

        syncEventBroker.publishEvent(farmId, "MASTER_DATA_UPDATED", toResponse(saved));

        return toResponse(saved);
    }

    @Override
    @Transactional
    public MasterDataResponse toggleMasterDataStatus(Long farmId, Long id, CustomUserDetails user) {
        if (!isUserAuthorizedForMasterData(farmId, user)) {
            throw new AccessDeniedException("Access Denied: You do not have permission to manage Master-Data Lists on this farm.");
        }

        FarmMasterData existing = masterDataRepository.findById(id)
                .filter(m -> m.getFarmId().equals(farmId))
                .orElseThrow(() -> new NotFoundException("Master data entry not found with ID: " + id));

        MasterDataStatus oldStatus = existing.getStatus();
        MasterDataStatus newStatus = (oldStatus == MasterDataStatus.ACTIVE) ? MasterDataStatus.INACTIVE : MasterDataStatus.ACTIVE;
        existing.setStatus(newStatus);
        existing.setUpdatedBy(user != null ? user.getUsername() : "SYSTEM");

        FarmMasterData saved = masterDataRepository.save(existing);

        String actorName = (user != null && user.getUser() != null) ? user.getUser().getFullName() : "User";
        boolean owner = isPrimaryOwner(farmId, user);

        ConfigurationAuditLog auditLog = ConfigurationAuditLog.builder()
                .farmId(farmId)
                .actorId(user != null && user.getUser() != null ? user.getUser().getId() : null)
                .actorName(actorName)
                .actorRole(owner ? "PRIMARY_OWNER" : "FARM_MANAGER")
                .permissionUsed(owner ? "PRIMARY_OWNER" : "MANAGE_MASTER_DATA")
                .operationType("TOGGLE_STATUS")
                .entityType("MASTER_DATA")
                .entityName(saved.getName())
                .category(saved.getCategory().name())
                .previousValue("status=" + oldStatus)
                .newValue("status=" + newStatus)
                .details(String.format("Toggled status from %s to %s for '%s'", oldStatus, newStatus, saved.getName()))
                .build();
        auditLogRepository.save(auditLog);

        String actionVerb = (newStatus == MasterDataStatus.ACTIVE) ? "enabled" : "disabled";
        notifyOwnerIfManagerAction(farmId, user, actionVerb, saved);

        syncEventBroker.publishEvent(farmId, "MASTER_DATA_UPDATED", toResponse(saved));

        return toResponse(saved);
    }

    @Override
    @Transactional
    public MasterDataResponse deleteMasterData(Long farmId, Long id, CustomUserDetails user) {
        // Soft-deactivation as required by prompt
        return toggleMasterDataStatus(farmId, id, user);
    }

    private String generateCode(String name) {
        if (name == null || name.isBlank()) return "ITEM_" + System.currentTimeMillis() % 10000;
        return name.trim().toUpperCase().replaceAll("[^A-Z0-9]+", "_");
    }

    private MasterDataResponse toResponse(FarmMasterData e) {
        return MasterDataResponse.builder()
                .id(e.getId())
                .farmId(e.getFarmId())
                .category(e.getCategory())
                .parentCategory(e.getParentCategory())
                .name(e.getName())
                .code(e.getCode())
                .description(e.getDescription())
                .unit(e.getUnit())
                .status(e.getStatus())
                .isSystem(e.getIsSystem())
                .sortOrder(e.getSortOrder())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .createdBy(e.getCreatedBy())
                .updatedBy(e.getUpdatedBy())
                .build();
    }

    @Override
    @Transactional
    public void seedDefaultsIfEmpty(Long farmId) {
        if (farmId == null || masterDataRepository.countByFarmId(farmId) > 0) {
            return;
        }

        log.info("Seeding initial farm master data catalog for Farm ID {}", farmId);
        List<FarmMasterData> items = new ArrayList<>();

        // 1. Breeds (Country Chicken, Broiler, Other)
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Country Chicken", "Peruvidai", "PERUVIDAI", "Heavy-set native Tamil Nadu country breed with high disease resistance", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Country Chicken", "Siruvidai", "SIRUVIDAI", "Agile native Tamil Nadu country breed known for foraging ability", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Country Chicken", "Cross", "CROSS", "Hardy cross-breed country chicken optimized for egg laying and meat", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Country Chicken", "Kadaknath", "KADAKNATH", "Black meat chicken rich in protein and iron", null, 4));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Country Chicken", "Aseel", "ASEEL", "High stamina, strong indigenous gamefowl breed", null, 5));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Country Chicken", "Nattu Kozhi", "NATTU_KOZHI", "Traditional free-range desi indigenous chicken", null, 6));

        items.add(createSeed(farmId, MasterDataCategory.BREED, "Broiler", "Ross 308", "ROSS_308", "Fast growth rate with balanced meat yield", null, 10));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Broiler", "Cobb 500", "COBB_500", "High breast meat yield and efficient feed conversion", null, 11));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Broiler", "Hubbard", "HUBBARD", "Robust commercial broiler breed for variable climates", null, 12));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Broiler", "Vencobb", "VENCOBB", "Popular Indian commercial broiler breed", null, 13));

        items.add(createSeed(farmId, MasterDataCategory.BREED, "Other", "Rhode Island Red", "RIR", "Prolific egg layer and hardy dual-purpose breed", null, 20));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Other", "Leghorn", "LEGHORN", "Active, high-production white egg layer", null, 21));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Other", "Brahma", "BRAHMA", "Gentle giant breed with feather-covered shanks", null, 22));
        items.add(createSeed(farmId, MasterDataCategory.BREED, "Other", "Sussex", "SUSSEX", "Docile dual-purpose breed originating in Britain", null, 23));

        // 2. Feed Types
        items.add(createSeed(farmId, MasterDataCategory.FEED_TYPE, "Starter Feed", "Chick Starter Crumbs", "CHICK_STARTER", "High protein crumbs (20-22%) for chicks 0-4 weeks", "kg", 1));
        items.add(createSeed(farmId, MasterDataCategory.FEED_TYPE, "Grower Feed", "Grower Pellets", "GROWER_PELLETS", "Balanced nutrient formulation (16-18%) for developing pullets", "kg", 2));
        items.add(createSeed(farmId, MasterDataCategory.FEED_TYPE, "Layer Feed", "Premium Layer Mash", "LAYER_MASH", "High calcium mash (3.5-4% Ca) for active laying hens", "kg", 3));
        items.add(createSeed(farmId, MasterDataCategory.FEED_TYPE, "Breeder Feed", "Breeder Fortified Mash", "BREEDER_MASH", "Vitamins and trace mineral fortified feed for breeding roosters and hens", "kg", 4));
        items.add(createSeed(farmId, MasterDataCategory.FEED_TYPE, "Raw Grain", "Maize / Yellow Corn", "MAIZE", "Energy-dense crushed yellow corn for supplemental farm feeding", "kg", 5));
        items.add(createSeed(farmId, MasterDataCategory.FEED_TYPE, "Raw Grain", "Wheat Bran", "WHEAT_BRAN", "Fiber and mineral rich digestible wheat byproduct", "kg", 6));

        // 3. Payment Methods
        items.add(createSeed(farmId, MasterDataCategory.PAYMENT_METHOD, "Standard", "Cash", "CASH", "Direct physical cash payment at farm gate", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.PAYMENT_METHOD, "Digital UPI", "UPI", "UPI", "Unified Payments Interface instant transfer", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.PAYMENT_METHOD, "Digital UPI", "GPay", "GPAY", "Google Pay digital payment", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.PAYMENT_METHOD, "Digital UPI", "PhonePe", "PHONEPE", "PhonePe QR and VPA payment", null, 4));
        items.add(createSeed(farmId, MasterDataCategory.PAYMENT_METHOD, "Digital UPI", "Paytm", "PAYTM", "Paytm wallet and UPI payment", null, 5));
        items.add(createSeed(farmId, MasterDataCategory.PAYMENT_METHOD, "Banking", "Bank Transfer (NEFT/RTGS/IMPS)", "BANK_TRANSFER", "Direct electronic bank account transfer", null, 6));
        items.add(createSeed(farmId, MasterDataCategory.PAYMENT_METHOD, "Cards", "Debit / Credit Card", "CARD", "POS card swipe or online card processing", null, 7));

        // 4. Expense Categories
        items.add(createSeed(farmId, MasterDataCategory.EXPENSE_CATEGORY, "Operational", "Feed Purchases", "EXP_FEED", "Bulk feed bags, grains, and supplements procurement", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.EXPENSE_CATEGORY, "Healthcare", "Medicines & Vaccines", "EXP_MED", "Veterinary drugs, scheduled vaccines, and disinfectants", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.EXPENSE_CATEGORY, "Labor", "Labor & Wages", "EXP_LABOR", "Farm worker daily wages, overtime, and monthly salaries", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.EXPENSE_CATEGORY, "Utilities", "Electricity & Water", "EXP_UTIL", "Farm well pumping, brooder heating, and lighting utilities", null, 4));
        items.add(createSeed(farmId, MasterDataCategory.EXPENSE_CATEGORY, "Maintenance", "Equipment & Maintenance", "EXP_MAINT", "Repairs, feeders, drinkers, and pen netting upkeep", null, 5));
        items.add(createSeed(farmId, MasterDataCategory.EXPENSE_CATEGORY, "Logistics", "Transportation & Freight", "EXP_TRANS", "Bird delivery fuel and vendor shipping charges", null, 6));

        // 5. Income Categories
        items.add(createSeed(farmId, MasterDataCategory.INCOME_CATEGORY, "Flock", "Adult Chicken Sales", "INC_CHICKEN", "Revenue from live adult chicken sales", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.INCOME_CATEGORY, "Eggs", "Table Egg Sales", "INC_EGG", "Revenue from commercial table eggs sales", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.INCOME_CATEGORY, "Eggs", "Hatching Egg Sales", "INC_HATCH_EGG", "Premium revenue from fertile hatching eggs", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.INCOME_CATEGORY, "Chicks", "Day-Old Chick Sales", "INC_CHICKS", "Revenue from hatched day-old chicks and growers", null, 4));
        items.add(createSeed(farmId, MasterDataCategory.INCOME_CATEGORY, "By-Products", "Poultry Manure Sales", "INC_MANURE", "Organic poultry litter and manure sold to agricultural farms", null, 5));

        // 6. Health & Vaccines
        items.add(createSeed(farmId, MasterDataCategory.HEALTH_VACCINE, "Viral Vaccines", "Newcastle Disease (Lasota)", "VAX_NDV", "Live vaccine for Newcastle disease (eye drop or drinking water)", "doses", 1));
        items.add(createSeed(farmId, MasterDataCategory.HEALTH_VACCINE, "Viral Vaccines", "Infectious Bronchitis (IB)", "VAX_IB", "Respiratory coronavirus protection for pullets", "doses", 2));
        items.add(createSeed(farmId, MasterDataCategory.HEALTH_VACCINE, "Viral Vaccines", "Marek's Disease Vaccine", "VAX_MAREK", "Subcutaneous injection administered to day-old chicks", "doses", 3));
        items.add(createSeed(farmId, MasterDataCategory.HEALTH_VACCINE, "Viral Vaccines", "Fowl Pox Vaccine", "VAX_POX", "Wing-web puncture vaccine against avian pox virus", "doses", 4));
        items.add(createSeed(farmId, MasterDataCategory.HEALTH_VACCINE, "Parasitic Control", "Broad Spectrum Dewormer", "MED_DEWORM", "Oral albendazole/piperazine for internal parasite treatment", "ml", 5));
        items.add(createSeed(farmId, MasterDataCategory.HEALTH_VACCINE, "Supplements", "Vitamin B-Complex & Electrolytes", "MED_VITA", "Anti-stress hydration supplement during hot weather", "grams", 6));

        // 7. Egg Grades & Quality
        items.add(createSeed(farmId, MasterDataCategory.EGG_GRADE, "Grading", "Grade A (Large 55g+)", "GRADE_A", "Clean, unbroken shells with superior internal quality", "eggs", 1));
        items.add(createSeed(farmId, MasterDataCategory.EGG_GRADE, "Grading", "Grade B (Medium 45-55g)", "GRADE_B", "Standard commercial weight eggs for local consumption", "eggs", 2));
        items.add(createSeed(farmId, MasterDataCategory.EGG_GRADE, "Specialty", "Hatching Quality Egg", "HATCH_GRADE", "Fertile, uniform, undamaged egg designated for incubation", "eggs", 3));
        items.add(createSeed(farmId, MasterDataCategory.EGG_GRADE, "Cull", "Damaged / Cracked Egg", "DAMAGED_EGG", "Eggs with surface fractures or micro-cracks removed from inventory", "eggs", 4));

        // 8. Units of Measurement
        items.add(createSeed(farmId, MasterDataCategory.UNIT_OF_MEASUREMENT, "Mass", "Kilogram (kg)", "UNIT_KG", "Standard metric mass measurement", "kg", 1));
        items.add(createSeed(farmId, MasterDataCategory.UNIT_OF_MEASUREMENT, "Mass", "Gram (g)", "UNIT_GRAM", "Precision feeding and medication dosage mass unit", "g", 2));
        items.add(createSeed(farmId, MasterDataCategory.UNIT_OF_MEASUREMENT, "Volume", "Liter (L)", "UNIT_LITER", "Liquid disinfectant and water metric volume", "L", 3));
        items.add(createSeed(farmId, MasterDataCategory.UNIT_OF_MEASUREMENT, "Volume", "Milliliter (ml)", "UNIT_ML", "Liquid medication dosage unit", "ml", 4));
        items.add(createSeed(farmId, MasterDataCategory.UNIT_OF_MEASUREMENT, "Count", "Bird / Piece", "UNIT_PCS", "Individual live bird count", "birds", 5));
        items.add(createSeed(farmId, MasterDataCategory.UNIT_OF_MEASUREMENT, "Packaging", "Tray (30 Eggs)", "UNIT_TRAY", "Standard 30-egg pulp tray container", "trays", 6));
        items.add(createSeed(farmId, MasterDataCategory.UNIT_OF_MEASUREMENT, "Packaging", "Feed Bag (50 kg)", "UNIT_BAG", "Standard commercial 50 kg woven feed bag", "bags", 7));

        // 9. Customer Categories
        items.add(createSeed(farmId, MasterDataCategory.CUSTOMER_CATEGORY, "Commercial", "Wholesale Buyer", "CUST_WHOLESALE", "Bulk commercial distributor purchasing live chickens or crates", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.CUSTOMER_CATEGORY, "Commercial", "Retail Butcher Shop", "CUST_RETAIL", "Local retail meat stall buying frequent small batches", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.CUSTOMER_CATEGORY, "Hospitality", "Restaurant / Hotel", "CUST_HOTEL", "Direct supply to restaurants and catering businesses", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.CUSTOMER_CATEGORY, "Consumer", "Direct Consumer", "CUST_CONSUMER", "Individuals purchasing directly from farm gate", null, 4));

        // 10. Supplier Categories
        items.add(createSeed(farmId, MasterDataCategory.SUPPLIER_CATEGORY, "Feed", "Feed Mill Supplier", "SUPP_FEED", "Manufacturer supplying compounded poultry mash and pellets", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.SUPPLIER_CATEGORY, "Veterinary", "Veterinary Pharmacy", "SUPP_VET", "Authorized veterinary medical and vaccine distributor", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.SUPPLIER_CATEGORY, "Breeding", "Hatchery Breeder Partner", "SUPP_HATCHERY", "Certified hatchery supplying parent breeding stock and day-olds", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.SUPPLIER_CATEGORY, "Hardware", "Equipment & Coops Vendor", "SUPP_EQUIP", "Supplier of drinkers, automatic nipples, and brooder lights", null, 4));

        // 11. Inventory Item Categories
        items.add(createSeed(farmId, MasterDataCategory.INVENTORY_CATEGORY, "Consumables", "Feed Stock", "INV_FEED", "Stored bagged and loose poultry feeds", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.INVENTORY_CATEGORY, "Medical", "Medicines & Supplements", "INV_MED", "Stored vaccines, vitamins, and dewormers", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.INVENTORY_CATEGORY, "Materials", "Bedding & Wood Shavings", "INV_BEDDING", "Pine shavings and rice husks for poultry house litter", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.INVENTORY_CATEGORY, "Packaging", "Egg Trays & Cartons", "INV_PACK", "Egg storage pulp trays and transport cartons", null, 4));

        // 12. Reference Lists
        items.add(createSeed(farmId, MasterDataCategory.REFERENCE_LIST, "Housing", "Coop 1 (Brooder Unit)", "REF_COOP1", "Climate controlled rearing area for chicks", null, 1));
        items.add(createSeed(farmId, MasterDataCategory.REFERENCE_LIST, "Housing", "Coop 2 (Breeding Pens)", "REF_COOP2", "Individual pens for breeding pairs and natural clutches", null, 2));
        items.add(createSeed(farmId, MasterDataCategory.REFERENCE_LIST, "Housing", "Open Range Forage Area", "REF_RANGE", "Fenced outdoor pasture for country chicken free range", null, 3));
        items.add(createSeed(farmId, MasterDataCategory.REFERENCE_LIST, "Quarantine", "Isolation Sick Bay", "REF_QUARANTINE", "Separated bio-secure holding zone for ill birds", null, 4));

        masterDataRepository.saveAll(items);
        log.info("Successfully seeded {} default master data entries for Farm ID {}", items.size(), farmId);
    }

    private FarmMasterData createSeed(
            Long farmId, MasterDataCategory cat, String parent, String name, String code,
            String desc, String unit, int order
    ) {
        return FarmMasterData.builder()
                .farmId(farmId)
                .category(cat)
                .parentCategory(parent)
                .name(name)
                .code(code)
                .description(desc)
                .unit(unit)
                .status(MasterDataStatus.ACTIVE)
                .isSystem(true)
                .sortOrder(order)
                .createdBy("SYSTEM_SEED")
                .updatedBy("SYSTEM_SEED")
                .build();
    }
}
