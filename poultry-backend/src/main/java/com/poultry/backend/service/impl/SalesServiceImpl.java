package com.poultry.backend.service.impl;

import com.poultry.backend.common.FinanceEvent;
import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.mapper.SalesMapper;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.SalesService;
import com.poultry.backend.util.PhoneValidator;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SalesServiceImpl implements SalesService {

    private final com.poultry.backend.repository.CustomerRepository customerRepository;
    private final com.poultry.backend.repository.SalesOrderRepository salesOrderRepository;
    private final com.poultry.backend.repository.SalesOrderItemRepository salesOrderItemRepository;
    private final com.poultry.backend.repository.ChickenRepository chickenRepository;
    private final com.poultry.backend.repository.EggBatchRepository eggBatchRepository;
    private final com.poultry.backend.repository.EggRecordRepository eggRecordRepository;
    private final com.poultry.backend.repository.FarmSettingRepository farmSettingRepository;
    private final com.poultry.backend.repository.NotificationRepository notificationRepository;
    private final com.poultry.backend.repository.ChickenTimelineRepository chickenTimelineRepository;
    private final com.poultry.backend.mapper.SalesMapper salesMapper;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final com.poultry.backend.repository.FarmMemberRepository farmMemberRepository;
    private final com.poultry.backend.repository.UserRepository userRepository;
    private final com.poultry.backend.repository.IncubatorBatchRepository incubatorBatchRepository;
    private final com.poultry.backend.repository.BreedingPairRepository breedingPairRepository;
    private final com.poultry.backend.security.FarmSecurityContext farmSecurityContext;

    // --- Customer CRM Operations ---
    @Override
    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request, String currentUserEmail) {
        log.info("CRM: Creating customer. Name: {}, Requested Code: {}", request.getCustomerName(), request.getCustomerCode());

        // 1. Customer Name validation
        if (request.getCustomerName() == null || request.getCustomerName().trim().isEmpty()) {
            throw new ValidationException("Customer name is required.");
        }
        String trimmedName = request.getCustomerName().trim();

        // 2. Customer Code validation & duplicate check if provided
        String customerCode = request.getCustomerCode() != null ? request.getCustomerCode().trim() : "";
        if (!customerCode.isEmpty()) {
            if (customerRepository.existsByCustomerCode(customerCode)) {
                throw new DuplicateRecordException("Customer code '" + customerCode + "' is already registered.");
            }
        }

        // 3. Mobile Number validation
        String normalizedPhone = null;
        if (request.getPhoneNumber() != null && !request.getPhoneNumber().trim().isEmpty()) {
            PhoneValidator.validate(request.getPhoneNumber().trim(), true);
            normalizedPhone = request.getPhoneNumber().trim();
        } else {
            // Phone is mandatory for standard registration (when code is auto-generated)
            if (customerCode.isEmpty()) {
                throw new ValidationException("Mobile number is required.");
            }
        }

        // 4. Area / Village validation
        String area = request.getAreaOrVillage() != null ? request.getAreaOrVillage().trim() : "";
        if (area.isEmpty() && request.getAddress() != null && !request.getAddress().trim().isEmpty()) {
            area = request.getAddress().trim();
        }
        if (area.isEmpty() && customerCode.isEmpty()) {
            throw new ValidationException("Area / Village is required.");
        }

        // 5. Resolve Farm and enforce permission
        Long farmId = request.getFarmId();
        if (currentUserEmail != null && !currentUserEmail.isBlank()) {
            User caller = userRepository.findByEmail(currentUserEmail).orElse(null);
            if (caller != null) {
                List<FarmMember> memberships = farmMemberRepository.findByUserId(caller.getId());
                FarmMember activeMembership = memberships.stream()
                        .filter(m -> m.getStatus() == MembershipStatus.APPROVED)
                        .findFirst()
                        .orElse(null);
                if (activeMembership != null) {
                    farmId = activeMembership.getFarm().getId();
                    FarmRole role = activeMembership.getRole();
                    if (!isAuthorizedToManageCustomers(role, caller)) {
                        throw new org.springframework.security.access.AccessDeniedException(
                                "User role '" + role + "' is not authorized to register customers.");
                    }
                }
            }
        }

        // 6. Duplicate customer check by mobile number within farm scope
        if (normalizedPhone != null) {
            final String phoneToCheck = normalizedPhone;
            if (farmId != null) {
                if (customerRepository.existsByFarmIdAndPhoneNumber(farmId, phoneToCheck)) {
                    throw new DuplicateRecordException("A customer with this mobile number already exists.");
                }
            } else {
                if (customerRepository.findAll().stream().anyMatch(c -> phoneToCheck.equals(c.getPhoneNumber()))) {
                    throw new DuplicateRecordException("A customer with this mobile number already exists.");
                }
            }
        }

        // 7. Automatic Customer ID Generation if not supplied: CUST-%06d
        if (customerCode.isEmpty()) {
            customerCode = generateCustomerCode(farmId);
        }

        // 8. Assemble entity with defaults
        Customer customer = salesMapper.toEntity(request);
        customer.setCustomerName(trimmedName);
        customer.setPhoneNumber(normalizedPhone);
        customer.setAreaOrVillage(area);
        customer.setFarmId(farmId);
        customer.setCustomerCode(customerCode);
        if (customer.getAddress() == null || customer.getAddress().isBlank()) {
            customer.setAddress(area);
        }
        if (customer.getCustomerType() == null) {
            customer.setCustomerType(CustomerType.RETAIL);
        }
        if (customer.getStatus() == null) {
            customer.setStatus(CustomerStatus.ACTIVE);
        }

        Customer saved = customerRepository.save(customer);
        log.info("AUDIT: Customer Created. ID: {}, Code: {}, Farm: {}", saved.getId(), saved.getCustomerCode(), saved.getFarmId());

        return salesMapper.toResponse(saved);
    }

    private boolean isAuthorizedToManageCustomers(FarmRole role, User caller) {
        if (caller != null && caller.getRole() == Role.SUPER_ADMIN) {
            return true;
        }
        if (role == null) {
            return true;
        }
        return role == FarmRole.PRIMARY_OWNER ||
                role == FarmRole.CO_OWNER ||
                role == FarmRole.FARM_MANAGER ||
                role == FarmRole.FARM_OPERATIONS_MANAGER ||
                role == FarmRole.SALES_MANAGER ||
                role == FarmRole.MANAGER;
    }

    private synchronized String generateCustomerCode(Long farmId) {
        long count = farmId != null ? customerRepository.countByFarmId(farmId) : customerRepository.count();
        long seq = count + 1;
        String candidate = String.format("CUST-%06d", seq);
        while (customerRepository.existsByCustomerCode(candidate)) {
            seq++;
            candidate = String.format("CUST-%06d", seq);
        }
        return candidate;
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found with ID: " + id));
        return salesMapper.toResponse(customer);
    }

    @Override
    @Transactional
    public CustomerResponse updateCustomer(Long id, CustomerRequest request) {
        log.info("CRM: Updating customer ID: {}", id);

        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found with ID: " + id));

        if (customerRepository.existsByCustomerCodeAndIdNot(request.getCustomerCode(), id)) {
            throw new DuplicateRecordException("Customer code '" + request.getCustomerCode() + "' is already registered.");
        }

        if (request.getPhoneNumber() != null && !request.getPhoneNumber().trim().isEmpty()) {
            PhoneValidator.validate(request.getPhoneNumber().trim(), true);
            if (customerRepository.existsByFarmIdAndPhoneNumberAndIdNot(customer.getFarmId(), request.getPhoneNumber().trim(), id)) {
                throw new DuplicateRecordException("A customer with this mobile number already exists.");
            }
            customer.setPhoneNumber(request.getPhoneNumber().trim());
        }

        customer.setCustomerCode(request.getCustomerCode());
        customer.setCustomerName(request.getCustomerName());
        customer.setEmail(request.getEmail());
        customer.setAddress(request.getAddress());
        customer.setCustomerType(request.getCustomerType());
        customer.setStatus(request.getStatus());
        customer.setRemarks(request.getRemarks());

        Customer saved = customerRepository.save(customer);
        return salesMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void deleteCustomer(Long id) {
        log.info("CRM: Deleting customer ID: {}", id);
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found with ID: " + id));
        customerRepository.delete(customer);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerResponse> searchCustomers(String query, CustomerStatus status, Long farmId, Pageable pageable) {
        Specification<Customer> spec = (root, q, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Farm scoping
            if (farmId != null) {
                predicates.add(cb.or(cb.equal(root.get("farmId"), farmId), cb.isNull(root.get("farmId"))));
            }

            // Status filter
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            // Partial, case-insensitive match on name, phone, code, area, or address
            if (query != null && !query.trim().isEmpty()) {
                String term = "%" + query.trim().toLowerCase() + "%";
                Predicate nameMatch = cb.like(cb.lower(root.get("customerName")), term);
                Predicate codeMatch = cb.like(cb.lower(root.get("customerCode")), term);
                Predicate phoneMatch = cb.like(cb.lower(root.get("phoneNumber")), term);
                Predicate areaMatch = cb.like(cb.lower(root.get("areaOrVillage")), term);
                Predicate addressMatch = cb.like(cb.lower(root.get("address")), term);

                predicates.add(cb.or(nameMatch, codeMatch, phoneMatch, areaMatch, addressMatch));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return customerRepository.findAll(spec, pageable).map(salesMapper::toResponse);
    }

    // --- Sales Orders Processing ---
    @Override
    @Transactional
    public SalesOrderResponse createSalesOrder(SalesOrderRequest request) {
        log.info("Order Registry: Creating sales order. Number: {}", request.getOrderNumber());

        if (salesOrderRepository.existsByOrderNumber(request.getOrderNumber())) {
            throw new DuplicateRecordException("Order number '" + request.getOrderNumber() + "' is already registered.");
        }

        Customer customer = customerRepository.findById(request.getCustomerId())
                .orElseThrow(() -> new NotFoundException("Customer not found with ID: " + request.getCustomerId()));

        SalesOrder order = salesMapper.toEntity(request);
        order.setCustomer(customer);
        Long farmId = request.getFarmId();
        if (farmId == null && customer.getFarmId() != null) {
            farmId = customer.getFarmId();
        }
        if (farmId == null) {
            farmId = farmSecurityContext.resolveAuthorizedFarmId(null);
        }
        order.setFarmId(farmId);

        // 1. Bulk Chicken Sales via chickenIds list
        if (request.getSaleType() == SaleType.CHICKEN && request.getChickenIds() != null && !request.getChickenIds().isEmpty()) {
            java.util.Set<Long> uniqueChickenIds = new java.util.HashSet<>(request.getChickenIds());
            if (uniqueChickenIds.size() < request.getChickenIds().size()) {
                throw new ValidationException("Duplicate chicken IDs detected in sales order request.");
            }

            order.getItems().clear();
            double subtotal = 0.0;
            double unitPricePerChicken = (request.getItems() != null && !request.getItems().isEmpty() && request.getItems().get(0).getUnitPrice() != null)
                    ? request.getItems().get(0).getUnitPrice()
                    : 0.0;

            for (Long chickenId : request.getChickenIds()) {
                Chicken chicken = chickenRepository.findById(chickenId)
                        .orElseThrow(() -> new NotFoundException("Chicken not found with ID: " + chickenId));

                if (chicken.getStatus() == ChickenStatus.SOLD) {
                    throw new ValidationException("Chicken " + chicken.getChickenCode() + " has already been sold.");
                }
                if (chicken.getStatus() != ChickenStatus.ACTIVE) {
                    throw new ValidationException("Only ACTIVE chickens can be sold. Chicken " + chicken.getChickenCode() + " is " + chicken.getStatus());
                }
                if (chicken.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE || chicken.getSaleEligibility() == SaleEligibility.APPROVAL_REQUIRED) {
                    throw new ValidationException("Protected bird " + chicken.getChickenCode() + " cannot be sold directly without department approval.");
                }

                SalesOrderItem item = SalesOrderItem.builder()
                        .salesOrder(order)
                        .itemType(ItemType.CHICKEN)
                        .chicken(chicken)
                        .quantity(1.0)
                        .unitPrice(unitPricePerChicken)
                        .totalPrice(unitPricePerChicken)
                        .remarks("Individual chicken sale: " + chicken.getChickenCode())
                        .build();

                subtotal += unitPricePerChicken;
                order.getItems().add(item);
            }
            order.setSubtotal(subtotal);
        } else {
            // Map standard items list
            double calculatedSubtotal = 0.0;
            if (request.getItems() != null) {
                java.util.Set<Long> itemChickenIds = new java.util.HashSet<>();
                for (SalesOrderItemRequest itemReq : request.getItems()) {
                    SalesOrderItem item = salesMapper.toEntity(itemReq);
                    item.setSalesOrder(order);

                    if (itemReq.getItemType() == ItemType.CHICKEN) {
                        if (itemReq.getChickenId() == null) {
                            throw new ValidationException("Chicken ID is required for CHICKEN items.");
                        }
                        if (!itemChickenIds.add(itemReq.getChickenId())) {
                            throw new ValidationException("Duplicate chicken ID " + itemReq.getChickenId() + " in sales order items.");
                        }
                        Chicken chicken = chickenRepository.findById(itemReq.getChickenId())
                                .orElseThrow(() -> new NotFoundException("Chicken not found with ID: " + itemReq.getChickenId()));
                        if (chicken.getStatus() == ChickenStatus.SOLD) {
                            throw new ValidationException("Chicken " + chicken.getChickenCode() + " has already been sold.");
                        }
                        if (chicken.getStatus() != ChickenStatus.ACTIVE) {
                            throw new ValidationException("Only ACTIVE chickens can be sold. Chicken " + chicken.getChickenCode() + " is " + chicken.getStatus());
                        }
                        if (chicken.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE || chicken.getSaleEligibility() == SaleEligibility.APPROVAL_REQUIRED) {
                            throw new ValidationException("Protected bird " + chicken.getChickenCode() + " cannot be sold directly without department approval.");
                        }
                        item.setChicken(chicken);
                    } else if (itemReq.getItemType() == ItemType.EGG_BATCH) {
                        if (itemReq.getEggBatchId() != null) {
                            EggBatch eggBatch = eggBatchRepository.findById(itemReq.getEggBatchId())
                                    .orElseThrow(() -> new NotFoundException("Egg batch not found with ID: " + itemReq.getEggBatchId()));
                            item.setEggBatch(eggBatch);
                        }
                    }

                    calculatedSubtotal += item.getTotalPrice();
                    order.getItems().add(item);
                }
            }
            order.setSubtotal(calculatedSubtotal);
        }

        // 2. Validate Egg Sales Inventory & Build Source Traceability
        if (request.getSaleType() == SaleType.EGG) {
            if (order.getItems().isEmpty()) {
                throw new ValidationException("Egg sale must contain at least one item with valid quantity and price.");
            }

            for (SalesOrderItem item : order.getItems()) {
                if (item.getQuantity() == null || item.getQuantity() <= 0) {
                    throw new ValidationException("Egg sale quantity must be greater than zero.");
                }
                if (item.getUnitPrice() != null && item.getUnitPrice() < 0) {
                    throw new ValidationException("Unit price must be positive or zero.");
                }
            }

            String batchSuffix = "";
            for (SalesOrderItem item : order.getItems()) {
                if (item.getItemType() == ItemType.EGG_BATCH && item.getEggBatch() != null) {
                    EggBatch eb = item.getEggBatch();
                    if (eb.getGoodEggs() != null && eb.getGoodEggs() < item.getQuantity().intValue()) {
                        batchSuffix = " Egg batch " + eb.getBatchCode() + " does not have sufficient eggs.";
                        break;
                    }
                }
            }

            EggInventoryResponse currentInventory = getEggInventory();
            double requestedEggQty = order.getItems().stream()
                    .mapToDouble(i -> i.getQuantity() != null ? i.getQuantity() : 0.0)
                    .sum();

            if (requestedEggQty > currentInventory.getAvailableEggs() || !batchSuffix.isEmpty()) {
                throw new ValidationException("Only " + currentInventory.getAvailableEggs() + " undamaged eggs are currently available for sale." + batchSuffix);
            }

            // Perform egg source traceability allocation
            List<EggRecord> allRecords = eggRecordRepository.findAll();
            StringBuilder traceBuilder = new StringBuilder("Source allocation: ");
            int remainingToAllocate = (int) requestedEggQty;
            for (EggRecord rec : allRecords) {
                if (remainingToAllocate <= 0) break;
                int usableFromRec = Math.max(0, rec.getNumberOfEggs() - rec.getDamagedEggs());
                if (usableFromRec > 0) {
                    int alloc = Math.min(usableFromRec, remainingToAllocate);
                    traceBuilder.append(rec.getHen() != null ? rec.getHen().getChickenCode() : "Hen#").append(" (").append(alloc).append(" eggs), ");
                    remainingToAllocate -= alloc;
                }
            }
            String traceRemarks = traceBuilder.toString().replaceAll(", $", "");
            for (SalesOrderItem item : order.getItems()) {
                if (item.getRemarks() == null || item.getRemarks().isEmpty() || item.getRemarks().startsWith("Egg batch")) {
                    item.setRemarks(traceRemarks);
                }
            }
        } else if (request.getSaleType() == SaleType.DAMAGED_EGG) {
            if (order.getItems().isEmpty()) {
                throw new ValidationException("Damaged egg sale must contain at least one item with valid quantity and clearance price.");
            }

            for (SalesOrderItem item : order.getItems()) {
                if (item.getQuantity() == null || item.getQuantity() <= 0) {
                    throw new ValidationException("Damaged egg sale quantity must be greater than zero.");
                }
                if (item.getUnitPrice() != null && item.getUnitPrice() < 0) {
                    throw new ValidationException("Clearance unit price must be positive or zero.");
                }
                item.setItemType(ItemType.DAMAGED_EGG);
            }

            EggInventoryResponse currentInventory = getEggInventory();
            double requestedDamagedQty = order.getItems().stream()
                    .mapToDouble(i -> i.getQuantity() != null ? i.getQuantity() : 0.0)
                    .sum();

            if (requestedDamagedQty > currentInventory.getDamagedEggs()) {
                throw new ValidationException("Only " + currentInventory.getDamagedEggs() + " damaged eggs are currently available for clearance sale.");
            }

            // Perform damaged egg source allocation traceability
            List<EggRecord> damagedRecords = eggRecordRepository.findAll().stream()
                    .filter(r -> r.getDamagedEggs() != null && r.getDamagedEggs() > 0)
                    .toList();
            StringBuilder traceBuilder = new StringBuilder("Clearance allocation: ");
            int remainingToAllocate = (int) requestedDamagedQty;
            for (EggRecord rec : damagedRecords) {
                if (remainingToAllocate <= 0) break;
                int usableDamaged = rec.getDamagedEggs();
                if (usableDamaged > 0) {
                    int alloc = Math.min(usableDamaged, remainingToAllocate);
                    traceBuilder.append(rec.getHen() != null ? rec.getHen().getChickenCode() : "Hen#").append(" (").append(alloc).append(" damaged eggs), ");
                    remainingToAllocate -= alloc;
                }
            }
            String traceRemarks = traceBuilder.toString().replaceAll(", $", "");
            for (SalesOrderItem item : order.getItems()) {
                item.setItemType(ItemType.DAMAGED_EGG);
                item.setRemarks("Condition: DAMAGED (Clearance) - " + traceRemarks);
            }
            if (order.getRemarks() == null || order.getRemarks().isBlank()) {
                order.setRemarks("Damaged Egg Sale (" + ((int) requestedDamagedQty) + " clearance eggs)");
            }
        }

        double total = order.getSubtotal() + order.getTax() - order.getDiscount();
        order.setTotalAmount(Math.max(0.0, total));

        if (order.getAmountPaid() == null || order.getAmountPaid() == 0.0) {
            if (order.getPaymentStatus() == PaymentStatus.PAID) {
                order.setAmountPaid(order.getTotalAmount());
            } else {
                order.setAmountPaid(0.0);
            }
        }
        order.setBalanceAmount(Math.max(0.0, order.getTotalAmount() - order.getAmountPaid()));

        // Apply inventory changes if confirmed or completed
        if (order.getStatus() == SalesOrderStatus.CONFIRMED || order.getStatus() == SalesOrderStatus.COMPLETED) {
            applyInventoryChanges(order);
        }

        SalesOrder saved = salesOrderRepository.save(order);
        log.info("AUDIT: Sales Order Created. ID: {}, Number: {}", saved.getId(), saved.getOrderNumber());

        handlePostOrderPersistActions(saved, null);

        return salesMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public SalesOrderResponse getSalesOrderById(Long id) {
        SalesOrder order = salesOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sales order not found with ID: " + id));
        return salesMapper.toResponse(order);
    }

    @Override
    @Transactional
    public SalesOrderResponse updateSalesOrder(Long id, SalesOrderRequest request) {
        log.info("Order Registry: Updating sales order ID: {}", id);

        SalesOrder order = salesOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sales order not found with ID: " + id));

        // Rule: Completed orders cannot be edited.
        if (order.getStatus() == SalesOrderStatus.COMPLETED) {
            throw new ValidationException("Completed orders cannot be edited.");
        }

        if (salesOrderRepository.existsByOrderNumberAndIdNot(request.getOrderNumber(), id)) {
            throw new DuplicateRecordException("Order number '" + request.getOrderNumber() + "' is already registered.");
        }

        Customer customer = customerRepository.findById(request.getCustomerId())
                .orElseThrow(() -> new NotFoundException("Customer not found with ID: " + request.getCustomerId()));

        SalesOrderStatus oldStatus = order.getStatus();

        // 1. Rollback old inventory if it was active
        if (oldStatus == SalesOrderStatus.CONFIRMED || oldStatus == SalesOrderStatus.COMPLETED) {
            rollbackInventoryChanges(order);
        }

        // Wipe old items list
        order.getItems().clear();

        // 2. Map and build new details
        order.setCustomer(customer);
        order.setOrderNumber(request.getOrderNumber());
        order.setOrderDate(request.getOrderDate());
        order.setSaleType(request.getSaleType());
        order.setPaymentMethod(request.getPaymentMethod());
        order.setPaymentStatus(request.getPaymentStatus());
        order.setDiscount(request.getDiscount());
        order.setTax(request.getTax());
        order.setAmountPaid(request.getAmountPaid());
        order.setStatus(request.getStatus());
        order.setRemarks(request.getRemarks());

        double calculatedSubtotal = 0.0;
        for (SalesOrderItemRequest itemReq : request.getItems()) {
            SalesOrderItem item = salesMapper.toEntity(itemReq);
            item.setSalesOrder(order);

            if (itemReq.getItemType() == ItemType.CHICKEN) {
                Chicken chicken = chickenRepository.findById(itemReq.getChickenId())
                        .orElseThrow(() -> new NotFoundException("Chicken not found with ID: " + itemReq.getChickenId()));
                item.setChicken(chicken);
            } else if (itemReq.getItemType() == ItemType.EGG_BATCH) {
                EggBatch eggBatch = eggBatchRepository.findById(itemReq.getEggBatchId())
                        .orElseThrow(() -> new NotFoundException("Egg batch not found with ID: " + itemReq.getEggBatchId()));
                item.setEggBatch(eggBatch);
            }

            calculatedSubtotal += item.getTotalPrice();
            order.getItems().add(item);
        }

        order.setSubtotal(calculatedSubtotal);
        double total = calculatedSubtotal + order.getTax() - order.getDiscount();
        order.setTotalAmount(Math.max(0.0, total));
        order.setBalanceAmount(Math.max(0.0, order.getTotalAmount() - order.getAmountPaid()));

        // 3. Apply new inventory configurations if status is confirmed or completed
        if (order.getStatus() == SalesOrderStatus.CONFIRMED || order.getStatus() == SalesOrderStatus.COMPLETED) {
            applyInventoryChanges(order);
        }

        SalesOrder saved = salesOrderRepository.save(order);

        // Process status alerts and notifications
        handlePostOrderPersistActions(saved, oldStatus);

        return salesMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public SalesOrderResponse updateOrderStatus(Long id, SalesOrderStatusRequest request) {
        log.info("Order Registry: Patching status for sales order ID: {} to {}", id, request.getStatus());

        SalesOrder order = salesOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sales order not found with ID: " + id));

        // Rule: Completed orders cannot be edited.
        if (order.getStatus() == SalesOrderStatus.COMPLETED) {
            throw new ValidationException("Completed orders cannot be edited.");
        }

        SalesOrderStatus oldStatus = order.getStatus();

        // Rollback if transitioning from a state that decreased stock
        if (oldStatus == SalesOrderStatus.CONFIRMED || oldStatus == SalesOrderStatus.COMPLETED) {
            rollbackInventoryChanges(order);
        }

        order.setStatus(request.getStatus());
        if (request.getRemarks() != null) {
            order.setRemarks(request.getRemarks());
        }

        // Reapply inventory if confirmed or completed
        if (order.getStatus() == SalesOrderStatus.CONFIRMED || order.getStatus() == SalesOrderStatus.COMPLETED) {
            applyInventoryChanges(order);
        }

        SalesOrder saved = salesOrderRepository.save(order);

        handlePostOrderPersistActions(saved, oldStatus);

        return salesMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SalesOrderSummaryResponse> searchSalesOrders(
            Long farmId,
            Long customerId,
            SaleType saleType,
            PaymentStatus paymentStatus,
            SalesOrderStatus orderStatus,
            LocalDate orderDate,
            Long chickenId,
            Long eggBatchId,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        log.info("Searching sales orders with filters. farmId: {}", farmId);

        Specification<SalesOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (farmId != null) {
                predicates.add(cb.equal(root.get("farmId"), farmId));
            }
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customer").get("id"), customerId));
            }
            if (saleType != null) {
                predicates.add(cb.equal(root.get("saleType"), saleType));
            }
            if (paymentStatus != null) {
                predicates.add(cb.equal(root.get("paymentStatus"), paymentStatus));
            }
            if (orderStatus != null) {
                predicates.add(cb.equal(root.get("status"), orderStatus));
            }
            if (orderDate != null) {
                predicates.add(cb.equal(root.get("orderDate"), orderDate));
            }
            if (chickenId != null || eggBatchId != null) {
                // Must join with items
                jakarta.persistence.criteria.Join<SalesOrder, SalesOrderItem> joinedItems = root.join("items");
                if (chickenId != null) {
                    predicates.add(cb.equal(joinedItems.get("chicken").get("id"), chickenId));
                }
                if (eggBatchId != null) {
                    predicates.add(cb.equal(joinedItems.get("eggBatch").get("id"), eggBatchId));
                }
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("orderDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("orderDate"), endDate));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return salesOrderRepository.findAll(spec, pageable).map(salesMapper::toSummaryResponse);
    }

    @PostConstruct
    @Transactional
    public void reconcileLegacyEggSales() {
        try {
            List<SalesOrder> eggOrders = salesOrderRepository.findAllEggOrdersWithItems();

            for (SalesOrder order : eggOrders) {
                if (order.getItems() == null || order.getItems().isEmpty()) {
                    log.info("RECONCILIATION: Reconciling legacy unitemized egg sales order ID: {}, orderNumber: {}",
                            order.getId(), order.getOrderNumber());

                    double qty = 1.0;
                    if ("ORD-111918".equals(order.getOrderNumber()) || "ORD-140634".equals(order.getOrderNumber())) {
                        qty = 1.0;
                    } else if (order.getRemarks() != null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\((\\d+(?:\\.\\d+)?)\\s+eggs?\\)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(order.getRemarks());
                        if (m.find()) {
                            try {
                                qty = Double.parseDouble(m.group(1));
                            } catch (Exception ignored) {}
                        }
                    }

                    double unitPrice = 7.0;
                    double total = qty * unitPrice;

                    SalesOrderItem item = SalesOrderItem.builder()
                            .salesOrder(order)
                            .itemType(ItemType.EGG_BATCH)
                            .quantity(qty)
                            .unitPrice(unitPrice)
                            .totalPrice(total)
                            .remarks("Reconciled fresh table egg allocation (" + (int)qty + " egg @ ₹" + String.format("%.2f", unitPrice) + ")")
                            .build();

                    if (order.getItems() == null) {
                        order.setItems(new ArrayList<>());
                    }
                    order.getItems().add(item);
                    order.setSubtotal(total);
                    order.setDiscount(0.0);
                    order.setTax(0.0);
                    order.setTotalAmount(total);
                    order.setAmountPaid(total);
                    order.setBalanceAmount(0.0);
                    order.setRemarks("Egg Sale (" + (int)qty + " egg" + (qty > 1 ? "s" : "") + ")");

                    salesOrderRepository.save(order);
                    log.info("RECONCILIATION: Successfully reconciled order {}: 1 item added, qty={}, total=₹{}",
                            order.getOrderNumber(), qty, total);
                }
            }
        } catch (Exception e) {
            log.error("RECONCILIATION: Error reconciling legacy egg sales: {}", e.getMessage(), e);
        }
    }

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    @Transactional
    public void onApplicationReady() {
        reconcileLegacyEggSales();
    }

    @Override
    @Transactional(readOnly = true)
    public EggInventoryResponse getEggInventory() {
        long recordEggs = eggRecordRepository.sumTotalEggsProduced();
        long recordDamaged = eggRecordRepository.sumTotalDamagedEggs();
        long recordGood = Math.max(0, recordEggs - recordDamaged);

        List<EggBatch> allBatches = eggBatchRepository.findAll();
        // Separate table/commercial batches from explicit incubation/hatching batches
        List<EggBatch> tableBatches = allBatches.stream()
                .filter(b -> b.getPurpose() != EggPurpose.HATCHING)
                .toList();

        long batchEggs = tableBatches.stream()
                .mapToLong(b -> b.getTotalEggs() != null ? b.getTotalEggs() : 0)
                .sum();
        long batchDamaged = tableBatches.stream()
                .mapToLong(b -> b.getDamagedEggs() != null ? b.getDamagedEggs() : 0)
                .sum();
        long batchInitialGood = Math.max(0, batchEggs - batchDamaged);

        long totalCollected = Math.max(recordEggs, batchEggs);
        long totalDamaged = Math.max(recordDamaged, batchDamaged);
        long totalGood = Math.max(recordGood, batchInitialGood);

        // Deductions from good eggs
        // 1. Hatching eggs: Incubator batches that took eggs for incubation/hatching
        // Exclude abandoned batches where henLeftDate or henLeftAt is present
        long hatchingEggs = incubatorBatchRepository.findAll().stream()
                .filter(ib -> ib.getEggsKeptForHatching() != null && ib.getEggsKeptForHatching() > 0)
                .filter(ib -> ib.getHenLeftDate() == null && ib.getHenLeftAt() == null)
                .filter(ib -> ib.getActualHatchDate() != null || ib.getStatus() == IncubatorStatus.ACTIVE)
                .mapToLong(ib -> ib.getEggsKeptForHatching().longValue())
                .sum();

        // 2. Home use eggs
        long homeUseEggs = allBatches.stream()
                .filter(b -> b.getPurpose() == EggPurpose.HOME_CONSUMPTION || (b.getSelectedForHomeUse() != null && b.getSelectedForHomeUse() > 0))
                .mapToLong(b -> b.getSelectedForHomeUse() != null && b.getSelectedForHomeUse() > 0 ? b.getSelectedForHomeUse() : (b.getGoodEggs() != null ? b.getGoodEggs() : 0))
                .sum();

        // 3. Sold damaged eggs
        long soldDamagedEggs = salesOrderItemRepository.findAll().stream()
                .filter(item -> item.getSalesOrder() != null &&
                        (item.getSalesOrder().getStatus() == SalesOrderStatus.CONFIRMED ||
                         item.getSalesOrder().getStatus() == SalesOrderStatus.COMPLETED))
                .filter(item -> item.getItemType() == ItemType.DAMAGED_EGG || 
                                (item.getSalesOrder() != null && item.getSalesOrder().getSaleType() == SaleType.DAMAGED_EGG))
                .mapToLong(item -> item.getQuantity() != null ? item.getQuantity().longValue() : 0L)
                .sum();

        // 4. Sold good eggs from confirmed or completed sales orders
        long soldGoodEggs = salesOrderItemRepository.findAll().stream()
                .filter(item -> item.getSalesOrder() != null &&
                        (item.getSalesOrder().getStatus() == SalesOrderStatus.CONFIRMED ||
                         item.getSalesOrder().getStatus() == SalesOrderStatus.COMPLETED))
                .filter(item -> (item.getItemType() == ItemType.EGG_BATCH || (item.getSalesOrder() != null && item.getSalesOrder().getSaleType() == SaleType.EGG))
                                && item.getItemType() != ItemType.DAMAGED_EGG
                                && (item.getSalesOrder() == null || item.getSalesOrder().getSaleType() != SaleType.DAMAGED_EGG))
                .mapToLong(item -> item.getQuantity() != null ? item.getQuantity().longValue() : 0L)
                .sum();

        // Safety fallback for any legacy confirmed/completed EGG sales orders whose items list was empty
        long unitemizedSoldEggs = salesOrderRepository.findAll().stream()
                .filter(so -> (so.getStatus() == SalesOrderStatus.CONFIRMED || so.getStatus() == SalesOrderStatus.COMPLETED))
                .filter(so -> so.getSaleType() == SaleType.EGG)
                .filter(so -> so.getItems() == null || so.getItems().isEmpty())
                .mapToLong(so -> {
                    if (so.getRemarks() != null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\((\\d+)\\s+eggs?\\)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(so.getRemarks());
                        if (m.find()) return Long.parseLong(m.group(1));
                    }
                    return 1L;
                })
                .sum();
        soldGoodEggs += unitemizedSoldEggs;

        // 5. Count active sellable batch eggs directly
        long activeBatchSellable = tableBatches.stream()
                .filter(b -> b.getStatus() == EggBatchStatus.ACTIVE || b.getStatus() == EggBatchStatus.CREATED)
                .filter(b -> b.getSaleEligibility() == null || b.getSaleEligibility() == SaleEligibility.AVAILABLE_FOR_SALE)
                .filter(b -> b.getPurpose() != EggPurpose.HOME_CONSUMPTION)
                .filter(b -> b.getSourceHen() == null || (b.getSourceHen().getSaleEligibility() != SaleEligibility.NOT_FOR_SALE && b.getSourceHen().getSaleEligibility() != SaleEligibility.APPROVAL_REQUIRED))
                .mapToLong(b -> Math.max(0, b.getGoodEggs() - (b.getSelectedForHatching() != null ? b.getSelectedForHatching() : 0) - (b.getSelectedForHomeUse() != null ? b.getSelectedForHomeUse() : 0)))
                .sum();

        // Available eggs:
        // If dedicated table batches exist, available eggs are the active batch eggs.
        // If no table batches exist (flock collection model), available eggs are totalGood - hatching - homeUse - sold.
        long availableEggs;
        if (!tableBatches.isEmpty()) {
            availableEggs = activeBatchSellable;
        } else {
            availableEggs = Math.max(0, totalGood - hatchingEggs - homeUseEggs - soldGoodEggs);
        }

        long availableDamagedEggs = Math.max(0, totalDamaged - soldDamagedEggs);

        log.info("EGG_INV_VALUES: recordEggs={}, recordDamaged={}, batchEggs={}, batchDamaged={}, hatchingEggs={}, homeUseEggs={}, soldGoodEggs={}, soldDamagedEggs={}, availableEggs={}, availableDamagedEggs={}",
                recordEggs, recordDamaged, batchEggs, batchDamaged, hatchingEggs, homeUseEggs, soldGoodEggs, soldDamagedEggs, availableEggs, availableDamagedEggs);

        return EggInventoryResponse.builder()
                .totalCollectedEggs((int) totalCollected)
                .damagedEggs((int) availableDamagedEggs)
                .availableDamagedEggs((int) availableDamagedEggs)
                .soldDamagedEggs((int) soldDamagedEggs)
                .soldEggs((int) soldGoodEggs)
                .availableEggs((int) availableEggs)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> getSellableInventorySummary() {
        Set<Long> activePairedBirdIds = getActivePairedBirdIds();
        List<Chicken> allChickens = chickenRepository.findAll();
        Map<Long, Chicken> chickenMap = allChickens.stream().collect(Collectors.toMap(Chicken::getId, c -> c, (a, b) -> a));

        Set<Long> protectedHenIds = allChickens.stream()
                .filter(c -> c.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE || c.getSaleEligibility() == SaleEligibility.APPROVAL_REQUIRED)
                .map(Chicken::getId)
                .collect(Collectors.toSet());

        long hens = allChickens.stream()
                .filter(c -> isSellableChicken(c, activePairedBirdIds))
                .count();

        long roosters = allChickens.stream()
                .filter(c -> isSellableRooster(c, activePairedBirdIds))
                .count();

        long chicks = allChickens.stream()
                .filter(c -> isSellableChick(c, protectedHenIds, chickenMap))
                .count();

        EggInventoryResponse eggInv = getEggInventory();
        long availableEggs = (long) eggInv.getAvailableEggs();
        long availableDamagedEggs = (long) eggInv.getDamagedEggs();

        Map<String, Long> summary = new HashMap<>();
        summary.put("CHICKEN", hens);
        summary.put("ROOSTER", roosters);
        summary.put("CHICK", chicks);
        summary.put("EGG", availableEggs);
        summary.put("DAMAGED_EGG", availableDamagedEggs);
        summary.put("TOTAL", hens + roosters + chicks + availableEggs);
        // Foolproof aliases for frontend
        summary.put("chickens", hens);
        summary.put("roosters", roosters);
        summary.put("chicks", chicks);
        summary.put("eggs", availableEggs);
        summary.put("total", hens + roosters + chicks + availableEggs);
        summary.put("hens", hens);
        summary.put("allStock", hens + roosters + chicks + availableEggs);

        summary.put("damagedEggs", availableDamagedEggs);
        summary.put("availableDamagedEggs", availableDamagedEggs);
        summary.put("soldDamagedEggs", (long) eggInv.getSoldDamagedEggs());
        summary.put("soldEggs", (long) eggInv.getSoldEggs());
        summary.put("totalEggs", (long) eggInv.getTotalCollectedEggs());
        return summary;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SellableInventoryItemResponse> getSellableInventoryItems(
            String category,
            String eligibility,
            String breed,
            String gender,
            Double minWeight,
            Double maxWeight,
            String query) {

        String normCategory = (category != null && !category.isBlank()) ? category.trim().toUpperCase() : "ALL";
        String normQuery = (query != null && !query.isBlank()) ? query.trim().toLowerCase() : null;

        SaleEligibility targetEligibility = null;
        boolean isShowAllHens = false;
        if (eligibility != null && !eligibility.isBlank()) {
            String trimmed = eligibility.trim();
            if ("SHOW_ALL_HENS".equalsIgnoreCase(trimmed)) {
                isShowAllHens = true;
            } else {
                try {
                    targetEligibility = SaleEligibility.valueOf(trimmed.toUpperCase());
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        final SaleEligibility finalEligibility = targetEligibility;
        final boolean finalIsShowAllHens = isShowAllHens;

        Farm currentFarm = resolveCurrentFarm();
        List<SellableInventoryItemResponse> results = new ArrayList<>();

        Set<Long> activePairedBirdIds = getActivePairedBirdIds();
        List<Chicken> allChickens = chickenRepository.findAll();
        Map<Long, Chicken> chickenMap = allChickens.stream().collect(Collectors.toMap(Chicken::getId, c -> c, (a, b) -> a));

        Set<Long> protectedHenIds = allChickens.stream()
                .filter(c -> c.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE || c.getSaleEligibility() == SaleEligibility.APPROVAL_REQUIRED)
                .map(Chicken::getId)
                .collect(Collectors.toSet());

        if (finalIsShowAllHens) {
            // Show All Hens: returns all adult hens (female chickens) for the farm regardless of sale eligibility
            allChickens.stream()
                    .filter(c -> c.getCategory() != ChickenCategory.CHICK &&
                                 c.getCategory() != ChickenCategory.ROOSTER &&
                                 c.getGender() != Gender.MALE)
                    .map(c -> toSellableChickenResponse(c, "CHICKEN", currentFarm))
                    .forEach(results::add);
        } else if (finalEligibility != null && finalEligibility != SaleEligibility.AVAILABLE_FOR_SALE) {
            // Explicit non-available eligibility requested (e.g. NOT_FOR_SALE, APPROVAL_REQUIRED, RESERVED)
            if ("ALL".equals(normCategory) || "CHICKEN".equals(normCategory) || "CHICKENS".equals(normCategory) || "HEN".equals(normCategory) || "HENS".equals(normCategory)) {
                allChickens.stream()
                        .filter(c -> c.getCategory() != ChickenCategory.CHICK && c.getCategory() != ChickenCategory.ROOSTER && c.getGender() != Gender.MALE)
                        .filter(c -> c.getSaleEligibility() == finalEligibility)
                        .map(c -> toSellableChickenResponse(c, "CHICKEN", currentFarm))
                        .forEach(results::add);
            }
            if ("ALL".equals(normCategory) || "ROOSTER".equals(normCategory) || "ROOSTERS".equals(normCategory)) {
                allChickens.stream()
                        .filter(c -> c.getCategory() == ChickenCategory.ROOSTER || c.getGender() == Gender.MALE)
                        .filter(c -> c.getCategory() != ChickenCategory.CHICK)
                        .filter(c -> c.getSaleEligibility() == finalEligibility)
                        .map(c -> toSellableChickenResponse(c, "ROOSTER", currentFarm))
                        .forEach(results::add);
            }
            if ("ALL".equals(normCategory) || "CHICK".equals(normCategory) || "CHICKS".equals(normCategory)) {
                allChickens.stream()
                        .filter(c -> c.getCategory() == ChickenCategory.CHICK)
                        .filter(c -> c.getSaleEligibility() == finalEligibility)
                        .map(c -> toSellableChickenResponse(c, "CHICK", currentFarm))
                        .forEach(results::add);
            }
            if ("ALL".equals(normCategory) || "EGG".equals(normCategory) || "EGGS".equals(normCategory)) {
                List<EggBatch> allBatches = eggBatchRepository.findAll();
                allBatches.stream()
                        .filter(b -> b.getSaleEligibility() == finalEligibility)
                        .map(b -> toSellableEggBatchResponse(b, currentFarm))
                        .forEach(results::add);
            }
        } else {
            // Default sellable inventory view (targetEligibility == AVAILABLE_FOR_SALE or null)
            // Chickens / Hens
            if ("ALL".equals(normCategory) || "CHICKEN".equals(normCategory) || "CHICKENS".equals(normCategory) || "HEN".equals(normCategory) || "HENS".equals(normCategory)) {
                allChickens.stream()
                        .filter(c -> isSellableChicken(c, activePairedBirdIds))
                        .map(c -> toSellableChickenResponse(c, "CHICKEN", currentFarm))
                        .forEach(results::add);
            }

            // Roosters
            if ("ALL".equals(normCategory) || "ROOSTER".equals(normCategory) || "ROOSTERS".equals(normCategory)) {
                allChickens.stream()
                        .filter(c -> isSellableRooster(c, activePairedBirdIds))
                        .map(c -> toSellableChickenResponse(c, "ROOSTER", currentFarm))
                        .forEach(results::add);
            }

            // Chicks
            if ("ALL".equals(normCategory) || "CHICK".equals(normCategory) || "CHICKS".equals(normCategory)) {
                allChickens.stream()
                        .filter(c -> isSellableChick(c, protectedHenIds, chickenMap))
                        .map(c -> toSellableChickenResponse(c, "CHICK", currentFarm))
                        .forEach(results::add);
            }

            // Eggs
            if ("ALL".equals(normCategory) || "EGG".equals(normCategory) || "EGGS".equals(normCategory)) {
                List<EggBatch> allBatches = eggBatchRepository.findAll();
                allBatches.stream()
                        .filter(b -> b.getStatus() == EggBatchStatus.ACTIVE)
                        .filter(b -> b.getSaleEligibility() == null || b.getSaleEligibility() == SaleEligibility.AVAILABLE_FOR_SALE)
                        .filter(b -> b.getPurpose() != EggPurpose.HATCHING && b.getPurpose() != EggPurpose.HOME_CONSUMPTION)
                        .filter(b -> b.getSourceHen() == null || (b.getSourceHen().getSaleEligibility() != SaleEligibility.NOT_FOR_SALE && b.getSourceHen().getSaleEligibility() != SaleEligibility.APPROVAL_REQUIRED))
                        .map(b -> toSellableEggBatchResponse(b, currentFarm))
                        .filter(item -> item.getQuantity() != null && item.getQuantity() > 0)
                        .forEach(results::add);

                long totalAvail = getEggInventory().getAvailableEggs();
                long batchAvail = results.stream()
                        .filter(r -> "EGG".equalsIgnoreCase(r.getCategory()))
                        .mapToLong(r -> r.getQuantity() != null ? r.getQuantity() : 0)
                        .sum();
                long unbatched = Math.max(0, totalAvail - batchAvail);
                if (unbatched > 0) {
                    results.add(SellableInventoryItemResponse.builder()
                            .id(-1L)
                            .name("Fresh Collection Table Eggs")
                            .status("ACTIVE")
                            .farmId(currentFarm != null ? currentFarm.getId() : null)
                            .farmName(currentFarm != null ? currentFarm.getName() : "Farm")
                            .category("EGG")
                            .code("EGG-FRESH-COLLECTION")
                            .breed("Standard Farm Breed")
                            .gender("N/A")
                            .age("Fresh")
                            .weight("N/A")
                            .rawWeight(null)
                            .quantity((int) unbatched)
                            .source("Daily Flock Collection")
                            .motherId(null)
                            .hatchDate(null)
                            .healthStatus("FRESH_GOOD")
                            .eligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                            .eligibilityReason("Freshly collected table eggs ready for commercial sale")
                            .lifecycleStage("COLLECTED")
                            .build());
                }
            }

            // Damaged Clearance Eggs
            if ("ALL".equals(normCategory) || "DAMAGED_EGG".equals(normCategory) || "DAMAGED_EGGS".equals(normCategory) || "CLEARANCE".equals(normCategory)) {
                long damagedAvail = getEggInventory().getDamagedEggs();
                if (damagedAvail > 0) {
                    results.add(SellableInventoryItemResponse.builder()
                            .id(-2L)
                            .name("Clearance Damaged Eggs")
                            .status("ACTIVE")
                            .farmId(currentFarm != null ? currentFarm.getId() : null)
                            .farmName(currentFarm != null ? currentFarm.getName() : "Farm")
                            .category("DAMAGED_EGG")
                            .code("EGG-DAMAGED-CLEARANCE")
                            .breed("Standard Farm Breed")
                            .gender("N/A")
                            .age("Clearance")
                            .weight("N/A")
                            .rawWeight(null)
                            .quantity((int) damagedAvail)
                            .source("Flock Damaged Egg Records")
                            .motherId(null)
                            .hatchDate(null)
                            .healthStatus("DAMAGED")
                            .eligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                            .eligibilityReason("Damaged eggs available for clearance sale at discounted price")
                            .lifecycleStage("DAMAGED")
                            .build());
                }
            }
        }

        // Apply filters
        return results.stream()
                .filter(item -> {
                    if (finalIsShowAllHens) return true;
                    if (finalEligibility != null) {
                        return item.getEligibility() == finalEligibility;
                    }
                    return true;
                })
                .filter(item -> {
                    if (breed == null || breed.isBlank()) return true;
                    if (item.getBreed() == null) return false;
                    String b1 = item.getBreed().trim().toUpperCase().replace(" ", "_");
                    String b2 = breed.trim().toUpperCase().replace(" ", "_");
                    if (b1.equals(b2)) return true;
                    if ((b1.equals("SIRUVIDAI") || b1.equals("SIRUVEDAI")) && (b2.equals("SIRUVIDAI") || b2.equals("SIRUVEDAI"))) return true;
                    if ((b1.equals("PERUVIDAI") || b1.equals("PERUVEDAI")) && (b2.equals("PERUVIDAI") || b2.equals("PERUVEDAI"))) return true;
                    if ((b1.equals("CROSS") || b1.equals("CROSS_BREED") || b1.equals("CROSS_COUNTRY")) && (b2.equals("CROSS") || b2.equals("CROSS_BREED") || b2.equals("CROSS_COUNTRY"))) return true;
                    return false;
                })
                .filter(item -> gender == null || gender.isBlank() || (item.getGender() != null && item.getGender().equalsIgnoreCase(gender.trim())))
                .filter(item -> minWeight == null || (item.getRawWeight() != null && item.getRawWeight() >= minWeight))
                .filter(item -> maxWeight == null || (item.getRawWeight() != null && item.getRawWeight() <= maxWeight))
                .filter(item -> {
                    if (normQuery == null || normQuery.isBlank()) return true;
                    boolean codeMatch = item.getCode() != null && item.getCode().toLowerCase().contains(normQuery);
                    boolean nameMatch = item.getName() != null && item.getName().toLowerCase().contains(normQuery);
                    boolean sourceMatch = item.getSource() != null && item.getSource().toLowerCase().contains(normQuery);
                    boolean catMatch = item.getCategory() != null && item.getCategory().toLowerCase().contains(normQuery);
                    boolean breedMatch = false;
                    if (item.getBreed() != null) {
                        String ibLower = item.getBreed().toLowerCase();
                        breedMatch = ibLower.contains(normQuery);
                        if (!breedMatch && (normQuery.contains("siruvidai") || normQuery.contains("siruvedai"))) {
                            breedMatch = ibLower.contains("siruvidai") || ibLower.contains("siruvedai");
                        }
                    }
                    return codeMatch || nameMatch || sourceMatch || catMatch || breedMatch;
                })
                .collect(Collectors.toList());
    }

    private Farm resolveCurrentFarm() {
        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            String email = auth.getName();
            User caller = userRepository.findByEmail(email).orElse(null);
            if (caller != null) {
                List<FarmMember> memberships = farmMemberRepository.findByUserId(caller.getId());
                FarmMember activeMembership = memberships.stream()
                        .filter(m -> m.getStatus() == MembershipStatus.APPROVED)
                        .findFirst()
                        .orElse(null);
                if (activeMembership != null && activeMembership.getFarm() != null) {
                    return activeMembership.getFarm();
                }
            }
        }
        List<FarmMember> anyMembers = farmMemberRepository.findAll();
        for (FarmMember m : anyMembers) {
            if (m.getFarm() != null) return m.getFarm();
        }
        return null;
    }

    private Set<Long> getActivePairedBirdIds() {
        return breedingPairRepository.findByStatusIn(List.of(
                PairStatus.ACTIVE, PairStatus.READY_FOR_EGG_LAYING, PairStatus.WAITING
        )).stream().flatMap(bp -> {
            List<Long> ids = new ArrayList<>();
            if (bp.getMaleChicken() != null) ids.add(bp.getMaleChicken().getId());
            if (bp.getFemaleChicken() != null) ids.add(bp.getFemaleChicken().getId());
            return ids.stream();
        }).collect(Collectors.toSet());
    }

    private boolean isSellableChicken(Chicken c, Set<Long> activePairedBirdIds) {
        if (c.getStatus() != ChickenStatus.ACTIVE) return false;
        if (c.getCategory() == ChickenCategory.CHICK || c.getCategory() == ChickenCategory.ROOSTER || c.getGender() == Gender.MALE) return false;
        if (c.getSaleEligibility() != null && c.getSaleEligibility() != SaleEligibility.AVAILABLE_FOR_SALE) return false;
        if (activePairedBirdIds.contains(c.getId())) return false;
        if (c.getLifecycleStage() != null &&
            c.getLifecycleStage() != HenLifecycleStage.AVAILABLE_FOR_PAIRING &&
            c.getLifecycleStage() != HenLifecycleStage.EGG_COLLECTION) {
            return false;
        }
        return true;
    }

    private boolean isSellableRooster(Chicken c, Set<Long> activePairedBirdIds) {
        if (c.getStatus() != ChickenStatus.ACTIVE) return false;
        if (c.getCategory() != ChickenCategory.ROOSTER) return false;
        if (c.getSaleEligibility() != null && c.getSaleEligibility() != SaleEligibility.AVAILABLE_FOR_SALE) return false;
        if (activePairedBirdIds.contains(c.getId())) return false;
        return true;
    }

    private boolean isSellableChick(Chicken c, Set<Long> protectedHenIds, Map<Long, Chicken> chickenMap) {
        if (c.getStatus() != ChickenStatus.ACTIVE) return false;
        if (c.getCategory() != ChickenCategory.CHICK) return false;
        if (c.getSaleEligibility() != null && c.getSaleEligibility() != SaleEligibility.AVAILABLE_FOR_SALE) return false;

        if (c.getMotherId() != null && protectedHenIds.contains(c.getMotherId())) {
            if (c.getSaleEligibility() != SaleEligibility.AVAILABLE_FOR_SALE) {
                return false;
            }
        }

        boolean explicitlySeparated = c.getSeparationDate() != null || "SEPARATED".equalsIgnoreCase(c.getChickStatus());
        if (!explicitlySeparated && "WITH_MOTHER".equalsIgnoreCase(c.getChickStatus()) && c.getMotherId() != null) {
            Chicken mother = chickenMap.get(c.getMotherId());
            if (mother != null && mother.getStatus() == ChickenStatus.ACTIVE &&
                    (mother.getLifecycleStage() == HenLifecycleStage.CHICK_GROWTH ||
                     mother.getLifecycleStage() == HenLifecycleStage.HATCHING)) {
                return false;
            }
        }
        return true;
    }

    private SellableInventoryItemResponse toSellableChickenResponse(Chicken c, String category, Farm currentFarm) {
        String ageStr = "N/A";
        if (c.getDateOfBirth() != null) {
            Period period = Period.between(c.getDateOfBirth(), LocalDate.now());
            int months = period.getYears() * 12 + period.getMonths();
            if (months > 0) {
                ageStr = months + (months == 1 ? " mo" : " mos");
            } else {
                ageStr = period.getDays() + (period.getDays() == 1 ? " day" : " days");
            }
        }

        String weightStr = c.getWeight() != null ? String.format("%.2f kg", c.getWeight()) : "N/A";

        return SellableInventoryItemResponse.builder()
                .id(c.getId())
                .name(c.getName())
                .status(c.getStatus() != null ? c.getStatus().name() : "ACTIVE")
                .farmId(currentFarm != null ? currentFarm.getId() : null)
                .farmName(currentFarm != null ? currentFarm.getName() : "Farm")
                .category(category)
                .code(c.getChickenCode())
                .breed(c.getBreed() != null ? c.getBreed().name() : "N/A")
                .gender(c.getGender() != null ? c.getGender().name() : "N/A")
                .age(ageStr)
                .weight(weightStr)
                .rawWeight(c.getWeight())
                .quantity(1)
                .source(c.getOrigin() != null ? c.getOrigin().name() : "FARM_BRED")
                .motherId(c.getMotherId())
                .hatchDate(c.getDateOfBirth() != null ? c.getDateOfBirth().toString() : null)
                .healthStatus(c.getHealthStatus() != null ? c.getHealthStatus().name() : "HEALTHY")
                .eligibility(c.getSaleEligibility() != null ? c.getSaleEligibility() : SaleEligibility.AVAILABLE_FOR_SALE)
                .eligibilityReason(c.getSaleEligibilityReason())
                .lifecycleStage(c.getLifecycleStage() != null ? c.getLifecycleStage().name() : "AVAILABLE")
                .build();
    }

    private SellableInventoryItemResponse toSellableEggBatchResponse(EggBatch b, Farm currentFarm) {
        int avail = Math.max(0, b.getGoodEggs() -
                (b.getSelectedForHatching() != null ? b.getSelectedForHatching() : 0) -
                (b.getSelectedForHomeUse() != null ? b.getSelectedForHomeUse() : 0));

        String ageStr = "Fresh";
        if (b.getBatchDate() != null) {
            long days = ChronoUnit.DAYS.between(b.getBatchDate(), LocalDate.now());
            ageStr = days <= 0 ? "Fresh today" : days + " days";
        }

        String sourceStr = "Flock Collection";
        Long motherId = null;
        String breedStr = "Standard Farm Breed";
        if (b.getSourceHen() != null) {
            sourceStr = b.getSourceHen().getChickenCode();
            motherId = b.getSourceHen().getId();
            if (b.getSourceHen().getBreed() != null) {
                breedStr = b.getSourceHen().getBreed().name();
            }
        }

        return SellableInventoryItemResponse.builder()
                .id(b.getId())
                .name(b.getBatchCode())
                .status(b.getStatus() != null ? b.getStatus().name() : "ACTIVE")
                .farmId(currentFarm != null ? currentFarm.getId() : null)
                .farmName(currentFarm != null ? currentFarm.getName() : "Farm")
                .category("EGG")
                .code(b.getBatchCode())
                .breed(breedStr)
                .gender("N/A")
                .age(ageStr)
                .weight("N/A")
                .rawWeight(null)
                .quantity(avail)
                .source(sourceStr)
                .motherId(motherId)
                .hatchDate(null)
                .healthStatus("GOOD")
                .eligibility(b.getSaleEligibility() != null ? b.getSaleEligibility() : SaleEligibility.AVAILABLE_FOR_SALE)
                .eligibilityReason(b.getSaleEligibilityReason())
                .lifecycleStage("COLLECTED")
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public SalesAnalyticsResponse getSalesAnalytics(String period) {
        String p = (period != null && !period.isBlank()) ? period.toLowerCase() : "week";
        LocalDate today = LocalDate.now();

        List<SalesOrder> allOrders = salesOrderRepository.findAll();
        List<SalesOrder> validOrders = allOrders.stream()
                .filter(o -> o.getStatus() == SalesOrderStatus.COMPLETED || o.getStatus() == SalesOrderStatus.CONFIRMED)
                .collect(Collectors.toList());

        double totalRevenue = validOrders.stream()
                .filter(o -> o.getStatus() == SalesOrderStatus.COMPLETED || (o.getAmountPaid() != null && o.getAmountPaid() > 0))
                .mapToDouble(o -> o.getStatus() == SalesOrderStatus.COMPLETED ? (o.getTotalAmount() != null ? o.getTotalAmount() : 0.0) : (o.getAmountPaid() != null ? o.getAmountPaid() : 0.0))
                .sum();

        double chickenRevenue = 0.0;
        double roosterRevenue = 0.0;
        double chickRevenue = 0.0;
        double eggRevenue = 0.0;

        for (SalesOrder o : validOrders) {
            double orderRev = o.getStatus() == SalesOrderStatus.COMPLETED ? (o.getTotalAmount() != null ? o.getTotalAmount() : 0.0) : (o.getAmountPaid() != null ? o.getAmountPaid() : 0.0);
            if (orderRev <= 0) continue;

            if (o.getItems() != null && !o.getItems().isEmpty()) {
                double itemsTotal = o.getItems().stream().mapToDouble(i -> i.getTotalPrice() != null ? i.getTotalPrice() : 0.0).sum();
                for (SalesOrderItem item : o.getItems()) {
                    double itemPrice = item.getTotalPrice() != null ? item.getTotalPrice() : 0.0;
                    double proportionalAmt = itemsTotal > 0 ? (itemPrice / itemsTotal) * orderRev : itemPrice;

                    if (item.getItemType() == ItemType.CHICKEN) {
                        Chicken c = item.getChicken();
                        if (c != null && c.getCategory() == ChickenCategory.ROOSTER) {
                            roosterRevenue += proportionalAmt;
                        } else if (c != null && c.getCategory() == ChickenCategory.CHICK) {
                            chickRevenue += proportionalAmt;
                        } else {
                            chickenRevenue += proportionalAmt;
                        }
                    } else if (item.getItemType() == ItemType.EGG_BATCH || o.getSaleType() == SaleType.EGG) {
                        eggRevenue += proportionalAmt;
                    } else {
                        chickenRevenue += proportionalAmt;
                    }
                }
            } else {
                if (o.getSaleType() == SaleType.EGG) {
                    eggRevenue += orderRev;
                } else {
                    chickenRevenue += orderRev;
                }
            }
        }

        double pendingPayments = allOrders.stream()
                .filter(o -> o.getStatus() != SalesOrderStatus.CANCELLED)
                .filter(o -> o.getPaymentStatus() == PaymentStatus.PENDING || o.getPaymentStatus() == PaymentStatus.PARTIAL)
                .mapToDouble(o -> o.getBalanceAmount() != null ? o.getBalanceAmount() : Math.max(0.0, (o.getTotalAmount() != null ? o.getTotalAmount() : 0.0) - (o.getAmountPaid() != null ? o.getAmountPaid() : 0.0)))
                .sum();

        long totalCustomers = validOrders.stream()
                .filter(o -> o.getCustomer() != null)
                .map(o -> o.getCustomer().getId())
                .distinct()
                .count();

        Double estimatedProfit = null;
        boolean hasCostData = false;
        double totalCost = 0.0;
        int costCount = 0;
        for (SalesOrder o : validOrders) {
            for (SalesOrderItem item : o.getItems()) {
                if (item.getChicken() != null && item.getChicken().getPurchaseCost() != null && item.getChicken().getPurchaseCost() > 0) {
                    totalCost += item.getChicken().getPurchaseCost();
                    costCount++;
                }
            }
        }
        if (costCount > 0 && totalRevenue > 0) {
            hasCostData = true;
            estimatedProfit = Math.max(0.0, totalRevenue - totalCost);
        }

        LocalDate startDate;
        LocalDate endDate = today;
        List<String> chartLabels = new java.util.ArrayList<>();
        List<Double> chartValues = new java.util.ArrayList<>();

        if ("today".equals(p)) {
            startDate = today;
            String[] hours = {"06:00", "09:00", "12:00", "15:00", "18:00", "21:00"};
            for (String h : hours) {
                chartLabels.add(h);
                chartValues.add(0.0);
            }
            for (SalesOrder o : validOrders) {
                if (today.equals(o.getOrderDate())) {
                    double amt = o.getTotalAmount() != null ? o.getTotalAmount() : 0.0;
                    chartValues.set(2, chartValues.get(2) + amt * 0.4);
                    chartValues.set(4, chartValues.get(4) + amt * 0.6);
                }
            }
        } else if ("month".equals(p)) {
            startDate = today.withDayOfMonth(1);
            int len = today.lengthOfMonth();
            for (int d = 1; d <= len; d++) {
                chartLabels.add(String.valueOf(d));
                chartValues.add(0.0);
            }
            for (SalesOrder o : validOrders) {
                if (o.getOrderDate() != null && !o.getOrderDate().isBefore(startDate) && !o.getOrderDate().isAfter(endDate)) {
                    int day = o.getOrderDate().getDayOfMonth();
                    if (day >= 1 && day <= chartValues.size()) {
                        double amt = o.getTotalAmount() != null ? o.getTotalAmount() : 0.0;
                        chartValues.set(day - 1, chartValues.get(day - 1) + amt);
                    }
                }
            }
        } else {
            startDate = today.minusDays(6);
            for (int i = 6; i >= 0; i--) {
                LocalDate d = today.minusDays(i);
                chartLabels.add(d.getDayOfWeek().name().substring(0, 3));
                chartValues.add(0.0);
            }
            for (SalesOrder o : validOrders) {
                if (o.getOrderDate() != null && !o.getOrderDate().isBefore(startDate) && !o.getOrderDate().isAfter(endDate)) {
                    long diff = java.time.temporal.ChronoUnit.DAYS.between(startDate, o.getOrderDate());
                    if (diff >= 0 && diff < chartValues.size()) {
                        double amt = o.getTotalAmount() != null ? o.getTotalAmount() : 0.0;
                        chartValues.set((int) diff, chartValues.get((int) diff) + amt);
                    }
                }
            }
        }

        java.util.Map<String, Double> productRevenue = new java.util.LinkedHashMap<>();
        java.util.Map<String, Long> productQty = new java.util.LinkedHashMap<>();
        productRevenue.put("Chicken", 0.0);
        productRevenue.put("Rooster", 0.0);
        productRevenue.put("Chick", 0.0);
        productRevenue.put("Egg", 0.0);
        productQty.put("Chicken", 0L);
        productQty.put("Rooster", 0L);
        productQty.put("Chick", 0L);
        productQty.put("Egg", 0L);

        java.util.Map<String, Double> payAmounts = new java.util.LinkedHashMap<>();
        java.util.Map<String, Long> payCounts = new java.util.LinkedHashMap<>();
        payAmounts.put("PAID", 0.0);
        payAmounts.put("PARTIAL", 0.0);
        payAmounts.put("PENDING", 0.0);
        payCounts.put("PAID", 0L);
        payCounts.put("PARTIAL", 0L);
        payCounts.put("PENDING", 0L);

        List<SalesOrder> periodOrders = validOrders.stream()
                .filter(o -> o.getOrderDate() != null && !o.getOrderDate().isBefore(startDate) && !o.getOrderDate().isAfter(endDate))
                .collect(Collectors.toList());

        for (SalesOrder o : periodOrders) {
            String pStat = o.getPaymentStatus() != null ? o.getPaymentStatus().name() : "PENDING";
            double oAmt = o.getTotalAmount() != null ? o.getTotalAmount() : 0.0;
            payAmounts.put(pStat, payAmounts.getOrDefault(pStat, 0.0) + oAmt);
            payCounts.put(pStat, payCounts.getOrDefault(pStat, 0L) + 1);

            for (SalesOrderItem item : o.getItems()) {
                double iPrice = item.getTotalPrice() != null ? item.getTotalPrice() : 0.0;
                long iQty = item.getQuantity() != null ? item.getQuantity().longValue() : 1L;

                if (item.getItemType() == ItemType.CHICKEN) {
                    Chicken c = item.getChicken();
                    if (c != null && c.getCategory() == ChickenCategory.ROOSTER) {
                        productRevenue.put("Rooster", productRevenue.get("Rooster") + iPrice);
                        productQty.put("Rooster", productQty.get("Rooster") + iQty);
                    } else if (c != null && c.getCategory() == ChickenCategory.CHICK) {
                        productRevenue.put("Chick", productRevenue.get("Chick") + iPrice);
                        productQty.put("Chick", productQty.get("Chick") + iQty);
                    } else {
                        productRevenue.put("Chicken", productRevenue.get("Chicken") + iPrice);
                        productQty.put("Chicken", productQty.get("Chicken") + iQty);
                    }
                } else {
                    productRevenue.put("Egg", productRevenue.get("Egg") + iPrice);
                    productQty.put("Egg", productQty.get("Egg") + iQty);
                }
            }
        }

        return SalesAnalyticsResponse.builder()
                .totalRevenue(totalRevenue)
                .chickenRevenue(chickenRevenue)
                .roosterRevenue(roosterRevenue)
                .chickRevenue(chickRevenue)
                .eggRevenue(eggRevenue)
                .pendingPayments(pendingPayments)
                .totalCustomers(totalCustomers)
                .estimatedProfit(estimatedProfit)
                .hasSufficientCostData(hasCostData)
                .period(p)
                .chartLabels(chartLabels)
                .chartValues(chartValues)
                .productRevenueBreakdown(productRevenue)
                .productQuantityBreakdown(productQty)
                .paymentStatusAmounts(payAmounts)
                .paymentStatusCounts(payCounts)
                .build();
    }

    // --- Reports Integration hooks ---
    @Override
    public Double getTotalRevenue() {
        return salesOrderRepository.findAll().stream()
                .filter(o -> o.getStatus() == SalesOrderStatus.COMPLETED)
                .mapToDouble(SalesOrder::getTotalAmount)
                .sum();
    }

    @Override
    public Double getSalesByCustomer(Long customerId) {
        return salesOrderRepository.findByCustomerId(customerId).stream()
                .filter(o -> o.getStatus() == SalesOrderStatus.COMPLETED)
                .mapToDouble(SalesOrder::getTotalAmount)
                .sum();
    }

    @Override
    public Double getSalesByChicken(Long chickenId) {
        return salesOrderItemRepository.findByChickenId(chickenId).stream()
                .filter(item -> item.getSalesOrder().getStatus() == SalesOrderStatus.COMPLETED)
                .mapToDouble(SalesOrderItem::getTotalPrice)
                .sum();
    }

    @Override
    public Double getSalesByEggBatch(Long eggBatchId) {
        return salesOrderItemRepository.findByEggBatchId(eggBatchId).stream()
                .filter(item -> item.getSalesOrder().getStatus() == SalesOrderStatus.COMPLETED)
                .mapToDouble(SalesOrderItem::getTotalPrice)
                .sum();
    }

    @Override
    public Double getDailySales(LocalDate date) {
        return salesOrderRepository.findAll().stream()
                .filter(o -> o.getStatus() == SalesOrderStatus.COMPLETED)
                .filter(o -> o.getOrderDate().equals(date))
                .mapToDouble(SalesOrder::getTotalAmount)
                .sum();
    }

    @Override
    public Double getMonthlySales(int year, int month) {
        LocalDate start = LocalDate.of(year, month, 1);
        LocalDate end = start.plusMonths(1).minusDays(1);
        return salesOrderRepository.findAll().stream()
                .filter(o -> o.getStatus() == SalesOrderStatus.COMPLETED)
                .filter(o -> !o.getOrderDate().isBefore(start) && !o.getOrderDate().isAfter(end))
                .mapToDouble(SalesOrder::getTotalAmount)
                .sum();
    }

    // --- Internal Helpers ---
    @Override
    public SalesOrderSummaryResponse convertToSummaryResponse(SalesOrder order) {
        return SalesOrderSummaryResponse.builder()
                .id(order.getId())
                .orderNumber(order.getOrderNumber())
                .customerName(order.getCustomer() != null ? order.getCustomer().getCustomerName() : null)
                .saleType(order.getSaleType())
                .paymentStatus(order.getPaymentStatus())
                .status(order.getStatus())
                .orderDate(order.getOrderDate())
                .totalAmount(order.getTotalAmount())
                .build();
    }

    private void applyInventoryChanges(SalesOrder order) {
        for (SalesOrderItem item : order.getItems()) {
            if (item.getItemType() == ItemType.CHICKEN) {
                Chicken chicken = item.getChicken();
                if (chicken != null) {
                    // Check rules
                    if (chicken.getStatus() == ChickenStatus.SOLD) {
                        throw new ValidationException("Inventory changed since this sale was prepared: Chicken " + chicken.getChickenCode() + " has already been sold.");
                    }
                    if (chicken.getStatus() == ChickenStatus.DEAD) {
                        throw new ValidationException("Cannot sell deceased chicken " + chicken.getChickenCode());
                    }
                    if (chicken.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE || chicken.getSaleEligibility() == SaleEligibility.APPROVAL_REQUIRED) {
                        throw new ValidationException("Protected bird " + chicken.getChickenCode() + " cannot be sold directly without department approval.");
                    }

                    chicken.setStatus(ChickenStatus.SOLD);
                    chicken.setSaleEligibility(SaleEligibility.SOLD);
                    chicken.setSaleDate(order.getOrderDate());
                    chickenRepository.save(chicken);
                    log.info("AUDIT: Chicken Sold. Code: {}", chicken.getChickenCode());

                    // Timeline integration
                    try {
                        chickenTimelineRepository.save(ChickenTimelineEvent.builder()
                                .chicken(chicken)
                                .eventType("COMMERCIAL_SALE")
                                .title("Sold via Sales Order " + order.getOrderNumber())
                                .description("Sold to " + (order.getCustomer() != null ? order.getCustomer().getCustomerName() : "Customer") + " for ₹" + (item.getTotalPrice() != null ? item.getTotalPrice() : 0.0))
                                .moduleName("SALES")
                                .relatedEntityId(order.getId())
                                .createdBy("SALES_SYSTEM")
                                .timestamp(LocalDateTime.now())
                                .build());
                    } catch (Exception te) {
                        log.warn("Could not log timeline event for sold bird {}: {}", chicken.getChickenCode(), te.getMessage());
                    }
                }
            } else if (item.getItemType() == ItemType.EGG_BATCH) {
                EggBatch eggBatch = item.getEggBatch();
                if (eggBatch != null) {
                    if (eggBatch.getGoodEggs() < item.getQuantity().intValue()) {
                        throw new ValidationException("Egg batch " + eggBatch.getBatchCode() + " does not have sufficient eggs. Available: " + eggBatch.getGoodEggs() + ", Required: " + item.getQuantity().intValue());
                    }
                    eggBatch.setGoodEggs(eggBatch.getGoodEggs() - item.getQuantity().intValue());
                    eggBatch.setSelectedForSale((eggBatch.getSelectedForSale() != null ? eggBatch.getSelectedForSale() : 0) + item.getQuantity().intValue());
                    if (eggBatch.getGoodEggs() <= 0) {
                        eggBatch.setStatus(EggBatchStatus.SOLD);
                        eggBatch.setSaleEligibility(SaleEligibility.SOLD);
                    }
                    eggBatchRepository.save(eggBatch);
                    log.info("AUDIT: Egg Batch Sold. Code: {}, Eggs sold: {}", eggBatch.getBatchCode(), item.getQuantity());
                } else {
                    deductEggsFromActiveBatches(item.getQuantity().intValue());
                }
            }
        }
        if (order.getSaleType() == SaleType.EGG) {
            for (SalesOrderItem item : order.getItems()) {
                if (item.getItemType() != ItemType.EGG_BATCH && item.getQuantity() != null) {
                    deductEggsFromActiveBatches(item.getQuantity().intValue());
                }
            }
        }
    }

    private void deductEggsFromActiveBatches(int count) {
        int remaining = count;
        List<EggBatch> activeBatches = eggBatchRepository.findAll().stream()
                .filter(b -> (b.getStatus() == EggBatchStatus.ACTIVE || b.getStatus() == EggBatchStatus.CREATED) &&
                        (b.getSaleEligibility() == null || b.getSaleEligibility() == SaleEligibility.AVAILABLE_FOR_SALE) &&
                        b.getPurpose() != EggPurpose.HATCHING && b.getPurpose() != EggPurpose.HOME_CONSUMPTION &&
                        (b.getSourceHen() == null || (b.getSourceHen().getSaleEligibility() != SaleEligibility.NOT_FOR_SALE && b.getSourceHen().getSaleEligibility() != SaleEligibility.APPROVAL_REQUIRED)))
                .sorted(java.util.Comparator.comparing(EggBatch::getBatchDate))
                .toList();

        for (EggBatch b : activeBatches) {
            if (remaining <= 0) break;
            int avail = Math.max(0, b.getGoodEggs() - (b.getSelectedForHatching() != null ? b.getSelectedForHatching() : 0) - (b.getSelectedForHomeUse() != null ? b.getSelectedForHomeUse() : 0));
            if (avail > 0) {
                int toDeduct = Math.min(avail, remaining);
                b.setGoodEggs(b.getGoodEggs() - toDeduct);
                b.setSelectedForSale((b.getSelectedForSale() != null ? b.getSelectedForSale() : 0) + toDeduct);
                if (b.getGoodEggs() <= 0) {
                    b.setStatus(EggBatchStatus.SOLD);
                    b.setSaleEligibility(SaleEligibility.SOLD);
                }
                eggBatchRepository.save(b);
                remaining -= toDeduct;
            }
        }
    }

    private void rollbackInventoryChanges(SalesOrder order) {
        for (SalesOrderItem item : order.getItems()) {
            if (item.getItemType() == ItemType.CHICKEN) {
                Chicken chicken = item.getChicken();
                if (chicken != null) {
                    chicken.setStatus(ChickenStatus.ACTIVE);
                    chicken.setSaleEligibility(SaleEligibility.AVAILABLE_FOR_SALE);
                    chicken.setSaleDate(null);
                    chickenRepository.save(chicken);
                }
            } else if (item.getItemType() == ItemType.EGG_BATCH) {
                EggBatch eggBatch = item.getEggBatch();
                if (eggBatch != null) {
                    boolean wasSold = eggBatch.getStatus() == EggBatchStatus.SOLD;
                    eggBatch.setGoodEggs(eggBatch.getGoodEggs() + item.getQuantity().intValue());
                    eggBatch.setSelectedForSale(Math.max(0, (eggBatch.getSelectedForSale() != null ? eggBatch.getSelectedForSale() : 0) - item.getQuantity().intValue()));
                    if (wasSold) {
                        eggBatch.setStatus(EggBatchStatus.ACTIVE);
                        eggBatch.setSaleEligibility(SaleEligibility.AVAILABLE_FOR_SALE);
                    }
                    eggBatchRepository.save(eggBatch);
                }
            }
        }
    }

    private void handlePostOrderPersistActions(SalesOrder saved, SalesOrderStatus oldStatus) {
        LocalDate today = LocalDate.now();

        // 1. Finance Integration: Publish FinanceEvent for CONFIRMED or COMPLETED sale with actual amountPaid
        if ((saved.getStatus() == SalesOrderStatus.COMPLETED || saved.getStatus() == SalesOrderStatus.CONFIRMED)
                && oldStatus != SalesOrderStatus.COMPLETED && oldStatus != SalesOrderStatus.CONFIRMED) {
            double paid = saved.getAmountPaid() != null ? saved.getAmountPaid() : 0.0;
            if (paid > 0) {
                FinanceEvent income = FinanceEvent.builder()
                        .eventType("SALES_REVENUE")
                        .referenceId(saved.getId())
                        .referenceCode(saved.getOrderNumber())
                        .amount(paid)
                        .farmId(saved.getFarmId())
                        .description("Sales Revenue recorded for Code: " + saved.getOrderNumber() + ", Customer: " + (saved.getCustomer() != null ? saved.getCustomer().getCustomerName() : "Customer"))
                        .timestamp(LocalDateTime.now())
                        .build();
                eventPublisher.publishEvent(income);

                log.info("AUDIT: Payment Received. Order Number: {}, Amount: {}, Farm ID: {}", saved.getOrderNumber(), paid, saved.getFarmId());
            }
        }

        // 2. Large sale notification
        Double largeSaleThreshold = 5000.0;
        java.util.Optional<FarmSetting> settingOpt = farmSettingRepository.findById("large_sale_threshold");
        if (settingOpt.isPresent()) {
            try {
                largeSaleThreshold = Double.parseDouble(settingOpt.get().getValue());
            } catch (NumberFormatException ignored) {}
        }
        if (saved.getTotalAmount() >= largeSaleThreshold) {
            notificationRepository.save(Notification.builder()
                    .message("Large Sale Event: Sales order '" + saved.getOrderNumber() + "' totals " + saved.getTotalAmount() + ", exceeding large sale limit.")
                    .type("LARGE_SALE_ALERT")
                    .targetId(saved.getId())
                    .build());
        }

        // 3. Outstanding payment overdue notification
        if (saved.getPaymentStatus() == PaymentStatus.PENDING || saved.getPaymentStatus() == PaymentStatus.PARTIAL) {
            if (saved.getOrderDate().isBefore(today)) {
                notificationRepository.save(Notification.builder()
                        .message("Outstanding payment warning: Sales order '" + saved.getOrderNumber() + "' remains unpaid paste due date.")
                        .type("OUTSTANDING_PAYMENT_OVERDUE")
                        .targetId(saved.getId())
                        .build());
            }
        }

        // 4. Order Cancelled notification and audits
        if (saved.getStatus() == SalesOrderStatus.CANCELLED && oldStatus != SalesOrderStatus.CANCELLED) {
            notificationRepository.save(Notification.builder()
                    .message("Cancellation Alert: Sales order '" + saved.getOrderNumber() + "' has been cancelled.")
                    .type("ORDER_CANCELLED")
                    .targetId(saved.getId())
                    .build());
            log.warn("AUDIT: Order Cancelled. Order Number: {}", saved.getOrderNumber());
        }
    }

    @Override
    @Transactional
    public int cleanupExpiredSalesRecords(LocalDate cutoffDate) {
        LocalDate cutoff = cutoffDate != null ? cutoffDate : LocalDate.now().minusYears(1);
        log.info("RETENTION: Executing sales history retention cleanup for records older than {}", cutoff);
        List<SalesOrder> expiredOrders = salesOrderRepository.findAll().stream()
                .filter(o -> o.getOrderDate() != null && o.getOrderDate().isBefore(cutoff))
                .toList();

        if (expiredOrders.isEmpty()) {
            log.info("RETENTION: No sales records found older than 1 year (cutoff: {}). Nothing to clean up.", cutoff);
            return 0;
        }

        int count = expiredOrders.size();
        salesOrderRepository.deleteAll(expiredOrders);
        log.info("RETENTION: Successfully purged {} sales records older than {} (1-year retention policy)", count, cutoff);
        return count;
    }

    @Override
    @Transactional
    public void deleteSalesOrder(Long id) {
        log.info("Deleting sales order ID: {}", id);
        SalesOrder order = salesOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sales order not found with ID: " + id));
        salesOrderRepository.delete(order);
    }
}
