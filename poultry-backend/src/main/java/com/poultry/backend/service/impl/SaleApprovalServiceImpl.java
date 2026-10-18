package com.poultry.backend.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.NotificationRequest;
import com.poultry.backend.dto.SaleApprovalDTOs.*;
import com.poultry.backend.dto.SalesAllocationDTOs.AllocatedItem;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.NotificationService;
import com.poultry.backend.service.SaleApprovalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SaleApprovalServiceImpl implements SaleApprovalService {

    private final SaleApprovalRequestRepository approvalRequestRepository;
    private final FarmRepository farmRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final ChickenRepository chickenRepository;
    private final EggBatchRepository eggBatchRepository;
    private final ChickenTimelineRepository chickenTimelineRepository;
    private final NotificationService notificationService;
    private final com.poultry.backend.service.EmailService emailService;
    private final ObjectMapper objectMapper;

    public static final Set<FarmRole> APPROVER_ROLES = Set.of(
            FarmRole.PRIMARY_OWNER,
            FarmRole.CO_OWNER,
            FarmRole.FARM_MANAGER,
            FarmRole.FARM_OPERATIONS_MANAGER,
            FarmRole.MANAGER,
            FarmRole.SUPERVISOR,
            FarmRole.INVENTORY_MANAGER
    );

    @Override
    @Transactional
    public SaleApprovalResponse createApprovalRequest(SaleApprovalCreateRequest request, String currentUserEmail) {
        log.info("Creating sale approval request for product: {}, requested: {}, protected: {}",
                request.getProductType(), request.getRequestedQuantity(), request.getProtectedQuantity());

        User caller = getUserByEmailOrThrow(currentUserEmail);
        Farm farm = resolveFarmForUser(request.getFarmId(), caller.getId());
        FarmMember membership = validateFarmMembership(farm.getId(), caller.getId());

        Customer customer = null;
        if (request.getCustomerId() != null) {
            customer = customerRepository.findById(request.getCustomerId()).orElse(null);
        }
        String customerName = customer != null ? customer.getCustomerName() : request.getCustomerName();
        if (customerName == null || customerName.isBlank()) {
            customerName = "Valued Customer";
        }

        // Determine department based on product type
        SaleApprovalDepartment department = resolveDepartment(request.getProductType());

        // Generate human-friendly sequential-style request code: APR-YYYY-XXXXX
        String requestCode = generateRequestCode();

        // Duplicate check: Prevent duplicate PENDING request for same item
        if (request.getItemCode() != null && !request.getItemCode().isBlank()) {
            if (approvalRequestRepository.existsByFarmIdAndItemCodeAndStatus(farm.getId(), request.getItemCode().trim(), SaleApprovalStatus.PENDING)) {
                throw new ValidationException("An active sale approval request is already pending for item " + request.getItemCode().trim() + ". Duplicate requests are disabled while pending review.");
            }
        }
        if (request.getItemId() != null) {
            if (approvalRequestRepository.existsByFarmIdAndItemIdAndStatus(farm.getId(), request.getItemId(), SaleApprovalStatus.PENDING)) {
                throw new ValidationException("An active sale approval request is already pending for this poultry item. Duplicate requests are disabled while pending review.");
            }
        }

        // Build source traceability details
        String sourceDetails = buildSourceDetails(request.getItems(), request.getProductType());
        String itemsJson = serializeItems(request.getItems());

        String defaultReason = request.getReason();
        if (defaultReason == null || defaultReason.isBlank()) {
            defaultReason = String.format("Customer requested quantity exceeds currently sellable %s inventory. %d protected item(s) require department approval.",
                    request.getProductType().toLowerCase(), request.getProtectedQuantity());
        }

        SaleApprovalRequest approvalRequest = SaleApprovalRequest.builder()
                .requestCode(requestCode)
                .farm(farm)
                .customer(customer)
                .customerName(customerName)
                .productType(request.getProductType().toUpperCase())
                .department(department)
                .requestedQuantity(request.getRequestedQuantity())
                .eligibleQuantity(request.getEligibleQuantity())
                .protectedQuantity(request.getProtectedQuantity())
                .reason(defaultReason)
                .sourceDetails(sourceDetails)
                .itemsJson(itemsJson)
                .itemId(request.getItemId())
                .itemCode(request.getItemCode() != null ? request.getItemCode().trim() : null)
                .motherHenId(request.getMotherHenId())
                .motherHenCode(request.getMotherHenCode() != null ? request.getMotherHenCode().trim() : null)
                .requesterRole(membership != null ? membership.getRole().name() : "WORKER")
                .requestedByEmail(caller.getEmail())
                .status(SaleApprovalStatus.PENDING)
                .requestedBy(caller.getFullName())
                .requestedAt(LocalDateTime.now())
                .build();

        SaleApprovalRequest saved = approvalRequestRepository.save(approvalRequest);
        log.info("AUDIT: Created Sale Approval Request ID: {}, Code: {}", saved.getId(), saved.getRequestCode());

        // Log timeline events for individual chickens/roosters/chicks
        logTimelineEventsForRequest(saved, request.getItems(), caller.getFullName());

        // Emit notification to authorized farm managers using existing notification system
        try {
            String itemDesc = saved.getProductType();
            if (saved.getItemCode() != null) {
                itemDesc += " (" + saved.getItemCode() + ")";
            }
            String notifMsg = String.format("%s requested permission to sell %d %s%s. Request: #%s",
                    caller.getFullName(), saved.getRequestedQuantity(), itemDesc,
                    saved.getMotherHenCode() != null ? " (Mother: " + saved.getMotherHenCode() + ")" : "",
                    saved.getRequestCode());

            notificationService.createNotification(NotificationRequest.builder()
                    .title("Sale Approval Request")
                    .message(notifMsg)
                    .notificationType(NotificationType.SALES)
                    .severity(Severity.WARNING)
                    .sourceModule(SourceModule.SALES)
                    .referenceType("SALE_APPROVAL_REQUEST")
                    .referenceId(saved.getId())
                    .recipientRole(RecipientRole.MANAGER)
                    .build());
        } catch (Exception e) {
            log.warn("Could not dispatch notification for approval request {}: {}", saved.getRequestCode(), e.getMessage());
        }

        // Email notification with deep link to authorized farm managers/owners
        try {
            List<FarmMember> managers = farmMemberRepository.findByFarmId(farm.getId()).stream()
                    .filter(m -> APPROVER_ROLES.contains(m.getRole()) && m.getStatus() == MembershipStatus.APPROVED)
                    .toList();
            for (FarmMember mgr : managers) {
                if (mgr.getUser() != null && mgr.getUser().getEmail() != null) {
                    String directLink = "http://localhost:3000/sales.html?approvalRequest=" + saved.getRequestCode();
                    String subject = "Sale Approval Required — SmartPoultry";
                    String body = String.format("A sale approval request has been submitted.\n\n"
                            + "Farm:\n%s\n\n"
                            + "Requested By:\n%s\n\n"
                            + "Role:\n%s\n\n"
                            + "Item:\n%s\n\n"
                            + "Quantity:\n%d\n\n"
                            + "Mother Hen:\n%s\n\n"
                            + "Reason:\n%s\n\n"
                            + "Request ID:\n%s\n\n"
                            + "Action:\nReview Sale Approval at:\n%s\n",
                            farm.getName(),
                            caller.getFullName(),
                            membership.getRole().name(),
                            saved.getProductType() + (saved.getItemCode() != null ? " (" + saved.getItemCode() + ")" : ""),
                            saved.getRequestedQuantity(),
                            saved.getMotherHenCode() != null ? saved.getMotherHenCode() : "N/A",
                            saved.getReason(),
                            saved.getRequestCode(),
                            directLink);
                    emailService.sendEscalationEmail(mgr.getUser().getEmail(), subject, body);
                }
            }
        } catch (Exception e) {
            log.warn("Could not dispatch email notification for approval request {}: {}", saved.getRequestCode(), e.getMessage());
        }

        return mapToResponse(saved, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SaleApprovalResponse> getApprovalRequests(Long farmId, SaleApprovalStatus status, String currentUserEmail) {
        User caller = getUserByEmailOrThrow(currentUserEmail);
        Farm farm = resolveFarmForUser(farmId, caller.getId());
        FarmMember membership = validateFarmMembership(farm.getId(), caller.getId());

        boolean canApprove = APPROVER_ROLES.contains(membership.getRole());

        List<SaleApprovalRequest> list;
        if (status != null) {
            list = approvalRequestRepository.findByFarmIdAndStatusOrderByRequestedAtDesc(farm.getId(), status);
        } else {
            list = approvalRequestRepository.findByFarmIdOrderByRequestedAtDesc(farm.getId());
        }

        return list.stream()
                .map(r -> mapToResponse(r, canApprove))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public SaleApprovalResponse getApprovalRequestById(Long id, String currentUserEmail) {
        SaleApprovalRequest request = approvalRequestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sale approval request not found with ID: " + id));

        User caller = getUserByEmailOrThrow(currentUserEmail);
        FarmMember membership = validateFarmMembership(request.getFarm().getId(), caller.getId());
        boolean canApprove = APPROVER_ROLES.contains(membership.getRole());

        return mapToResponse(request, canApprove);
    }

    @Override
    @Transactional(readOnly = true)
    public SaleApprovalResponse getApprovalRequestByCode(String requestCode, String currentUserEmail) {
        SaleApprovalRequest request = approvalRequestRepository.findByRequestCode(requestCode)
                .orElseThrow(() -> new NotFoundException("Sale approval request not found with code: " + requestCode));

        User caller = getUserByEmailOrThrow(currentUserEmail);
        FarmMember membership = validateFarmMembership(request.getFarm().getId(), caller.getId());
        boolean canApprove = APPROVER_ROLES.contains(membership.getRole());

        return mapToResponse(request, canApprove);
    }

    @Override
    @Transactional
    public SaleApprovalResponse approveRequest(Long id, SaleApprovalDecisionRequest decision, String currentUserEmail) {
        SaleApprovalRequest request = approvalRequestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sale approval request not found with ID: " + id));

        User caller = getUserByEmailOrThrow(currentUserEmail);
        FarmMember membership = validateFarmMembership(request.getFarm().getId(), caller.getId());

        // Permission check: only authorized roles can approve
        if (!APPROVER_ROLES.contains(membership.getRole())) {
            throw new AccessDeniedException("Farm role " + membership.getRole() + " is not authorized to approve sales requests.");
        }

        // Must be PENDING (prevents double approval or approving rejected/cancelled)
        if (request.getStatus() != SaleApprovalStatus.PENDING) {
            throw new ValidationException("Only PENDING approval requests can be processed. Current status: " + request.getStatus());
        }

        List<AllocatedItem> items = deserializeItems(request.getItemsJson());

        // Re-validate inventory existence and status (Requirement 23 & Test 11)
        revalidateAndReserveInventory(request, items);

        request.setStatus(SaleApprovalStatus.APPROVED);
        request.setDecidedBy(caller.getFullName() + " (" + membership.getRole() + ")");
        request.setDecidedAt(LocalDateTime.now());
        request.setDecisionReason(decision != null && decision.getDecisionReason() != null && !decision.getDecisionReason().isBlank()
                ? decision.getDecisionReason()
                : "Approved for specific sale transaction");

        SaleApprovalRequest saved = approvalRequestRepository.save(request);
        log.info("AUDIT: Approved Sale Approval Request ID: {}, Code: {} by User: {}",
                saved.getId(), saved.getRequestCode(), caller.getEmail());

        // Log timeline events
        logTimelineDecision(saved, items, "SALE_APPROVED", "Sale Approval Granted",
                "Approved by " + caller.getFullName() + " (" + membership.getRole() + "). Inventory reserved.");

        // Notification
        try {
            notificationService.createNotification(NotificationRequest.builder()
                    .title("Sales Approval Approved")
                    .message(String.format("Approval request %s for %s (%d items) was approved by %s.",
                            saved.getRequestCode(), saved.getProductType(), saved.getProtectedQuantity(), caller.getFullName()))
                    .notificationType(NotificationType.SALES)
                    .severity(Severity.INFO)
                    .sourceModule(SourceModule.SALES)
                    .referenceType("SALE_APPROVAL_REQUEST")
                    .referenceId(saved.getId())
                    .recipientRole(RecipientRole.ALL)
                    .build());
        } catch (Exception ignored) {}

        // Send email notification to requester
        if (saved.getRequestedByEmail() != null && !saved.getRequestedByEmail().isBlank()) {
            try {
                String subject = "Sale Approval Granted — SmartPoultry";
                String body = String.format("Your sale approval request #%s for %s has been APPROVED by %s.\n\n"
                        + "You may now proceed to complete the sale on Sales Management:\n"
                        + "http://localhost:3000/sales.html\n",
                        saved.getRequestCode(), saved.getProductType(), saved.getDecidedBy());
                emailService.sendEscalationEmail(saved.getRequestedByEmail(), subject, body);
            } catch (Exception e) {
                log.warn("Could not dispatch approval email: {}", e.getMessage());
            }
        }

        return mapToResponse(saved, true);
    }

    @Override
    @Transactional
    public SaleApprovalResponse rejectRequest(Long id, SaleApprovalDecisionRequest decision, String currentUserEmail) {
        SaleApprovalRequest request = approvalRequestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sale approval request not found with ID: " + id));

        User caller = getUserByEmailOrThrow(currentUserEmail);
        FarmMember membership = validateFarmMembership(request.getFarm().getId(), caller.getId());

        // Permission check
        if (!APPROVER_ROLES.contains(membership.getRole())) {
            throw new AccessDeniedException("Farm role " + membership.getRole() + " is not authorized to reject sales requests.");
        }

        if (request.getStatus() != SaleApprovalStatus.PENDING) {
            throw new ValidationException("Only PENDING approval requests can be processed. Current status: " + request.getStatus());
        }

        if (decision == null || decision.getDecisionReason() == null || decision.getDecisionReason().trim().isEmpty()) {
            throw new ValidationException("Rejection reason is mandatory when rejecting a sales approval request.");
        }

        request.setStatus(SaleApprovalStatus.REJECTED);
        request.setDecidedBy(caller.getFullName() + " (" + membership.getRole() + ")");
        request.setDecidedAt(LocalDateTime.now());
        request.setDecisionReason(decision.getDecisionReason().trim());

        SaleApprovalRequest saved = approvalRequestRepository.save(request);
        log.info("AUDIT: Rejected Sale Approval Request ID: {}, Code: {} by User: {}",
                saved.getId(), saved.getRequestCode(), caller.getEmail());

        List<AllocatedItem> items = deserializeItems(request.getItemsJson());
        logTimelineDecision(saved, items, "SALE_REJECTED", "Sale Approval Rejected",
                "Rejected by " + caller.getFullName() + ". Reason: " + decision.getDecisionReason());

        try {
            notificationService.createNotification(NotificationRequest.builder()
                    .title("Sales Approval Rejected")
                    .message(String.format("Approval request %s for %s was rejected: %s",
                            saved.getRequestCode(), saved.getProductType(), decision.getDecisionReason()))
                    .notificationType(NotificationType.SALES)
                    .severity(Severity.WARNING)
                    .sourceModule(SourceModule.SALES)
                    .referenceType("SALE_APPROVAL_REQUEST")
                    .referenceId(saved.getId())
                    .recipientRole(RecipientRole.ALL)
                    .build());
        } catch (Exception ignored) {}

        // Send email notification to requester
        if (saved.getRequestedByEmail() != null && !saved.getRequestedByEmail().isBlank()) {
            try {
                String subject = "Sale Approval Rejected — SmartPoultry";
                String body = String.format("Your sale approval request #%s for %s has been REJECTED by %s.\n\n"
                        + "Reason:\n%s\n\n"
                        + "The requested inventory remains protected and cannot be sold directly.\n",
                        saved.getRequestCode(), saved.getProductType(), saved.getDecidedBy(), saved.getDecisionReason());
                emailService.sendEscalationEmail(saved.getRequestedByEmail(), subject, body);
            } catch (Exception e) {
                log.warn("Could not dispatch rejection email: {}", e.getMessage());
            }
        }

        return mapToResponse(saved, true);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> getApprovalCounts(Long farmId, String currentUserEmail) {
        User caller = getUserByEmailOrThrow(currentUserEmail);
        Farm farm = resolveFarmForUser(farmId, caller.getId());
        validateFarmMembership(farm.getId(), caller.getId());

        Map<String, Long> counts = new HashMap<>();
        counts.put("PENDING", approvalRequestRepository.countByFarmIdAndStatus(farm.getId(), SaleApprovalStatus.PENDING));
        counts.put("APPROVED", approvalRequestRepository.countByFarmIdAndStatus(farm.getId(), SaleApprovalStatus.APPROVED));
        counts.put("REJECTED", approvalRequestRepository.countByFarmIdAndStatus(farm.getId(), SaleApprovalStatus.REJECTED));
        counts.put("ALL", (long) approvalRequestRepository.findByFarmIdOrderByRequestedAtDesc(farm.getId()).size());
        return counts;
    }

    // --- Helper Methods ---

    private void revalidateAndReserveInventory(SaleApprovalRequest request, List<AllocatedItem> items) {
        if ((items == null || items.isEmpty()) && request.getItemId() != null) {
            Chicken chicken = chickenRepository.findById(request.getItemId())
                    .orElseThrow(() -> new ValidationException("Inventory changed since approval request: Chicken ID " + request.getItemId() + " no longer exists."));
            if (chicken.getStatus() == ChickenStatus.SOLD) {
                throw new ValidationException("Inventory changed since approval request: Chicken " + chicken.getChickenCode() + " has already been sold.");
            }
            chicken.setSaleEligibility(SaleEligibility.RESERVED);
            chicken.setSaleEligibilityReason("Reserved for Sale Approval Request " + request.getRequestCode());
            chickenRepository.save(chicken);
            return;
        }

        if (items == null || items.isEmpty()) {
            return;
        }

        for (AllocatedItem item : items) {
            if (item.getItemType() == ItemType.CHICKEN) {
                Chicken chicken = chickenRepository.findById(item.getReferenceId())
                        .orElseThrow(() -> new ValidationException("Inventory changed since approval request: Chicken ID " + item.getReferenceId() + " no longer exists."));

                if (chicken.getStatus() == ChickenStatus.SOLD) {
                    throw new ValidationException("Inventory changed since approval request: Chicken " + chicken.getChickenCode() + " has already been sold.");
                }
                if (chicken.getStatus() != ChickenStatus.ACTIVE) {
                    throw new ValidationException("Inventory changed since approval request: Chicken " + chicken.getChickenCode() + " is currently " + chicken.getStatus());
                }
                if (chicken.getSaleEligibility() == SaleEligibility.RESERVED) {
                    throw new ValidationException("Inventory conflict: Chicken " + chicken.getChickenCode() + " is already reserved for another transaction.");
                }

                // Reserve the bird for this specific approved request without making it globally available
                chicken.setSaleEligibility(SaleEligibility.RESERVED);
                chicken.setSaleEligibilityReason("Reserved for Sale Approval Request " + request.getRequestCode());
                chickenRepository.save(chicken);

            } else if (item.getItemType() == ItemType.EGG_BATCH) {
                EggBatch batch = eggBatchRepository.findById(item.getReferenceId())
                        .orElseThrow(() -> new ValidationException("Inventory changed since approval request: Egg Batch ID " + item.getReferenceId() + " no longer exists."));

                if (batch.getStatus() != EggBatchStatus.ACTIVE) {
                    throw new ValidationException("Inventory changed since approval request: Egg Batch " + batch.getBatchCode() + " is not ACTIVE.");
                }

                int availableEggs = batch.getGoodEggs() - (batch.getSelectedForSale() + batch.getSelectedForHatching() + batch.getSelectedForHomeUse());
                if (availableEggs < item.getQuantity()) {
                    throw new ValidationException("Inventory changed since approval request: Egg Batch " + batch.getBatchCode() + " has only " + availableEggs + " available eggs, but " + item.getQuantity() + " were requested.");
                }

                // Reserve the egg quantity via selectedForSale while preserving batch protection
                batch.setSelectedForSale(batch.getSelectedForSale() + item.getQuantity());
                eggBatchRepository.save(batch);
            }
        }
    }

    private String buildSourceDetails(List<AllocatedItem> items, String productType) {
        if (items == null || items.isEmpty()) {
            return "General protected " + productType.toLowerCase() + " inventory";
        }

        List<String> details = new ArrayList<>();
        for (AllocatedItem item : items) {
            if (item.getItemType() == ItemType.CHICKEN) {
                Optional<Chicken> birdOpt = chickenRepository.findById(item.getReferenceId());
                if (birdOpt.isPresent()) {
                    Chicken bird = birdOpt.get();
                    String detail = String.format("%s: %s (Breed: %s%s) - Reason: %s",
                            bird.getCategory(),
                            bird.getChickenCode(),
                            bird.getBreed(),
                            bird.getWeight() != null ? String.format(", %.2fkg", bird.getWeight()) : "",
                            bird.getSaleEligibilityReason() != null ? bird.getSaleEligibilityReason() : "Protected"
                    );
                    details.add(detail);
                } else {
                    details.add("Bird #" + item.getCode());
                }
            } else if (item.getItemType() == ItemType.EGG_BATCH) {
                Optional<EggBatch> batchOpt = eggBatchRepository.findById(item.getReferenceId());
                if (batchOpt.isPresent()) {
                    EggBatch batch = batchOpt.get();
                    String henCode = batch.getSourceHen() != null ? batch.getSourceHen().getChickenCode() : "General flock";
                    String detail = String.format("Egg Batch: %s (Source Hen: %s, Qty: %d) - Reason: %s",
                            batch.getBatchCode(),
                            henCode,
                            item.getQuantity(),
                            batch.getSaleEligibilityReason() != null ? batch.getSaleEligibilityReason() : "Protected eggs"
                    );
                    details.add(detail);
                } else {
                    details.add("Egg Batch #" + item.getCode() + " (" + item.getQuantity() + " eggs)");
                }
            }
        }

        return String.join("\n", details);
    }

    private void logTimelineEventsForRequest(SaleApprovalRequest request, List<AllocatedItem> items, String callerName) {
        if (items == null) return;
        for (AllocatedItem item : items) {
            if (item.getItemType() == ItemType.CHICKEN && item.getReferenceId() != null) {
                chickenRepository.findById(item.getReferenceId()).ifPresent(chicken -> {
                    chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                            .chicken(chicken)
                            .eventType("SALE_APPROVAL_REQUESTED")
                            .title("Sale Approval Requested")
                            .description(String.format("Approval requested (%s) for sale to %s by %s",
                                    request.getRequestCode(), request.getCustomerName(), callerName))
                            .createdBy(callerName)
                            .moduleName("SALES")
                            .relatedEntityId(request.getId())
                            .build());
                });
            }
        }
    }

    private void logTimelineDecision(SaleApprovalRequest request, List<AllocatedItem> items, String eventType, String title, String description) {
        if (items == null) return;
        for (AllocatedItem item : items) {
            if (item.getItemType() == ItemType.CHICKEN && item.getReferenceId() != null) {
                chickenRepository.findById(item.getReferenceId()).ifPresent(chicken -> {
                    chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                            .chicken(chicken)
                            .eventType(eventType)
                            .title(title)
                            .description(description)
                            .createdBy(request.getDecidedBy())
                            .moduleName("SALES")
                            .relatedEntityId(request.getId())
                            .build());
                });
            }
        }
    }

    private String serializeItems(List<AllocatedItem> items) {
        if (items == null || items.isEmpty()) return "[]";
        try {
            return objectMapper.writeValueAsString(items);
        } catch (Exception e) {
            log.error("Failed to serialize items to JSON", e);
            return "[]";
        }
    }

    private List<AllocatedItem> deserializeItems(String json) {
        if (json == null || json.isBlank() || "[]".equals(json.trim())) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<AllocatedItem>>() {});
        } catch (Exception e) {
            log.error("Failed to deserialize items JSON: {}", json, e);
            return Collections.emptyList();
        }
    }

    private synchronized String generateRequestCode() {
        int year = LocalDateTime.now().getYear();
        long count = approvalRequestRepository.count() + 1;
        return String.format("APR-%d-%05d", year, count);
    }

    private SaleApprovalDepartment resolveDepartment(String productType) {
        if (productType == null) return SaleApprovalDepartment.CHICKEN_MANAGEMENT;
        switch (productType.toUpperCase()) {
            case "CHICK":
                return SaleApprovalDepartment.CHICK_GROWTH;
            case "EGG":
                return SaleApprovalDepartment.EGG_COLLECTION;
            case "CHICKEN":
            case "ROOSTER":
            default:
                return SaleApprovalDepartment.CHICKEN_MANAGEMENT;
        }
    }

    private Farm resolveFarmForUser(Long farmId, Long userId) {
        if (farmId != null) {
            return farmRepository.findById(farmId)
                    .orElseThrow(() -> new NotFoundException("Farm not found with ID: " + farmId));
        }

        List<FarmMember> memberships = farmMemberRepository.findByUserId(userId);
        return memberships.stream()
                .filter(m -> m.getStatus() == MembershipStatus.APPROVED)
                .map(FarmMember::getFarm)
                .findFirst()
                .orElseThrow(() -> new ValidationException("User is not associated with an approved active farm."));
    }

    private FarmMember validateFarmMembership(Long farmId, Long userId) {
        FarmMember membership = farmMemberRepository.findByFarmIdAndUserId(farmId, userId)
                .orElseThrow(() -> new AccessDeniedException("You are not a member of this farm."));

        if (membership.getStatus() != MembershipStatus.APPROVED) {
            throw new AccessDeniedException("Your farm membership status is not approved.");
        }
        return membership;
    }

    private User getUserByEmailOrThrow(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found with email: " + email));
    }

    private SaleApprovalResponse mapToResponse(SaleApprovalRequest entity, boolean canApprove) {
        String deptLabel;
        switch (entity.getDepartment()) {
            case CHICKEN_MANAGEMENT:
                deptLabel = "Chicken Management";
                break;
            case EGG_COLLECTION:
                deptLabel = "Egg Collection";
                break;
            case CHICK_GROWTH:
                deptLabel = "Chick Growth";
                break;
            default:
                deptLabel = entity.getDepartment().name();
        }

        return SaleApprovalResponse.builder()
                .id(entity.getId())
                .requestCode(entity.getRequestCode())
                .farmId(entity.getFarm() != null ? entity.getFarm().getId() : null)
                .farmName(entity.getFarm() != null ? entity.getFarm().getName() : "Farm")
                .customerId(entity.getCustomer() != null ? entity.getCustomer().getId() : null)
                .customerName(entity.getCustomerName())
                .productType(entity.getProductType())
                .department(entity.getDepartment())
                .departmentLabel(deptLabel)
                .requestedQuantity(entity.getRequestedQuantity())
                .eligibleQuantity(entity.getEligibleQuantity())
                .protectedQuantity(entity.getProtectedQuantity())
                .reason(entity.getReason())
                .sourceDetails(entity.getSourceDetails())
                .itemsJson(entity.getItemsJson())
                .itemId(entity.getItemId())
                .itemCode(entity.getItemCode())
                .motherHenId(entity.getMotherHenId())
                .motherHenCode(entity.getMotherHenCode())
                .requesterRole(entity.getRequesterRole())
                .requestedByEmail(entity.getRequestedByEmail())
                .status(entity.getStatus())
                .requestedBy(entity.getRequestedBy())
                .requestedAt(entity.getRequestedAt())
                .decidedBy(entity.getDecidedBy())
                .decidedAt(entity.getDecidedAt())
                .decisionReason(entity.getDecisionReason())
                .salesOrderId(entity.getSalesOrderId())
                .canApprove(canApprove && entity.getStatus() == SaleApprovalStatus.PENDING)
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
