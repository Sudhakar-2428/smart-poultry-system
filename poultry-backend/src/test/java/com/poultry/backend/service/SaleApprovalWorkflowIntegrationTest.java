package com.poultry.backend.service;

import com.poultry.backend.dto.SaleApprovalDTOs.*;
import com.poultry.backend.dto.SalesAllocationDTOs.*;
import com.poultry.backend.dto.SalesOrderRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class SaleApprovalWorkflowIntegrationTest {

    @Autowired
    private SaleApprovalService approvalService;

    @Autowired
    private InventoryAllocationService allocationService;

    @Autowired
    private SalesService salesService;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private FarmMemberRepository farmMemberRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private SaleApprovalRequestRepository approvalRequestRepository;

    private Farm farmA;
    private Farm farmB;
    private User ownerA;
    private User workerA;
    private User ownerB;
    private Customer customer;

    @BeforeEach
    void setUp() {
        approvalRequestRepository.deleteAll();
        chickenRepository.deleteAll();
        eggBatchRepository.deleteAll();
        customerRepository.deleteAll();
        farmMemberRepository.deleteAll();
        farmRepository.deleteAll();
        userRepository.deleteAll();

        // Setup Farm A & Farm B
        farmA = farmRepository.save(Farm.builder()
                .name("Greenfield Farm A")
                .farmUniqueId("FRM-A-100")
                .joinCode("JOIN-A-100")
                .build());

        farmB = farmRepository.save(Farm.builder()
                .name("Sunrise Farm B")
                .farmUniqueId("FRM-B-200")
                .joinCode("JOIN-B-200")
                .build());

        // Setup Users
        ownerA = userRepository.save(User.builder()
                .fullName("Alice Owner")
                .email("alice@farm-a.com")
                .phoneNumber("9111111111")
                .password("secret")
                .role(Role.USER)
                .isActive(true)
                .build());

        workerA = userRepository.save(User.builder()
                .fullName("Bob Worker")
                .email("bob@farm-a.com")
                .phoneNumber("9222222222")
                .password("secret")
                .role(Role.USER)
                .isActive(true)
                .build());

        ownerB = userRepository.save(User.builder()
                .fullName("Charlie Farm B")
                .email("charlie@farm-b.com")
                .phoneNumber("9333333333")
                .password("secret")
                .role(Role.USER)
                .isActive(true)
                .build());

        // Setup Memberships
        farmMemberRepository.save(FarmMember.builder()
                .farm(farmA)
                .user(ownerA)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build());

        farmMemberRepository.save(FarmMember.builder()
                .farm(farmA)
                .user(workerA)
                .role(FarmRole.WORKER)
                .status(MembershipStatus.APPROVED)
                .build());

        farmMemberRepository.save(FarmMember.builder()
                .farm(farmB)
                .user(ownerB)
                .role(FarmRole.PRIMARY_OWNER)
                .status(MembershipStatus.APPROVED)
                .build());

        customer = customerRepository.save(Customer.builder()
                .customerCode("CUST-001")
                .customerName("ABC Poultry")
                .customerType(CustomerType.WHOLESALE)
                .status(CustomerStatus.ACTIVE)
                .build());
    }

    // -------------------------------------------------------------
    // TEST 1 — NORMAL CHICKEN
    // Customer: 10 chickens. Eligible: 15. Expected: 10 automatically allocated, 0 approval.
    // -------------------------------------------------------------
    @Test
    void test1_NormalChickenAllocation() {
        for (int i = 1; i <= 15; i++) {
            chickenRepository.save(Chicken.builder()
                    .chickenCode("CHK-NORM-" + i)
                    .category(ChickenCategory.LAYER)
                    .breed(Breed.COBB_500)
                    .gender(Gender.FEMALE)
                    .dateOfBirth(LocalDate.now().minusDays(100))
                    .status(ChickenStatus.ACTIVE)
                    .weight(1.8)
                    .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                    .build());
        }

        AllocationResult result = allocationService.allocateChickens(AllocationRequest.builder()
                .productType("CHICKEN")
                .quantity(10)
                .build());

        assertEquals(10, result.getMatchedQuantity());
        assertEquals(0, result.getApprovalRequiredQuantity());
        assertTrue(result.isFullyAllocated());
        assertEquals(10, result.getItems().size());
        assertTrue(result.getProtectedItems().isEmpty());
    }

    // -------------------------------------------------------------
    // TEST 2 — PROTECTED CHICKEN
    // Customer: 10 chickens. Eligible: 8. Protected: 2.
    // Expected: 8 available, 2 approval required. Approval request created. Protected not sold.
    // -------------------------------------------------------------
    @Test
    void test2_ProtectedChickenRequiresApproval() {
        for (int i = 1; i <= 8; i++) {
            chickenRepository.save(Chicken.builder()
                    .chickenCode("CHK-AVAIL-" + i)
                    .category(ChickenCategory.LAYER)
                    .breed(Breed.COBB_500)
                    .gender(Gender.FEMALE)
                    .dateOfBirth(LocalDate.now().minusDays(100))
                    .status(ChickenStatus.ACTIVE)
                    .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                    .build());
        }

        for (int i = 1; i <= 2; i++) {
            chickenRepository.save(Chicken.builder()
                    .chickenCode("CHK-PROT-" + i)
                    .category(ChickenCategory.LAYER)
                    .breed(Breed.COBB_500)
                    .gender(Gender.FEMALE)
                    .dateOfBirth(LocalDate.now().minusDays(100))
                    .status(ChickenStatus.ACTIVE)
                    .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                    .saleEligibilityReason("Breeding hen")
                    .build());
        }

        AllocationResult result = allocationService.allocateChickens(AllocationRequest.builder()
                .productType("CHICKEN")
                .quantity(10)
                .build());

        assertEquals(8, result.getMatchedQuantity());
        assertEquals(2, result.getApprovalRequiredQuantity());
        assertEquals(2, result.getProtectedItems().size());

        // Create approval request for the protected portion
        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("CHICKEN")
                .requestedQuantity(10)
                .eligibleQuantity(8)
                .protectedQuantity(2)
                .items(result.getProtectedItems())
                .build(), ownerA.getEmail());

        assertNotNull(approvalResp.getId());
        assertEquals(SaleApprovalStatus.PENDING, approvalResp.getStatus());
        assertEquals(SaleApprovalDepartment.CHICKEN_MANAGEMENT, approvalResp.getDepartment());

        // Verify protected chickens are NOT sold
        List<Chicken> protectedChickens = chickenRepository.findAll().stream()
                .filter(c -> c.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE)
                .toList();
        assertEquals(2, protectedChickens.size());
        for (Chicken c : protectedChickens) {
            assertEquals(ChickenStatus.ACTIVE, c.getStatus());
        }
    }

    // -------------------------------------------------------------
    // TEST 3 — NORMAL EGGS
    // Customer: 20 eggs. Eligible: 35. Expected: 20 allocated, 0 approval.
    // -------------------------------------------------------------
    @Test
    void test3_NormalEggsAllocation() {
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("EGG-BATCH-NORM")
                .batchDate(LocalDate.now())
                .totalEggs(35)
                .goodEggs(35)
                .status(EggBatchStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .build());

        AllocationResult result = allocationService.allocateEggs(AllocationRequest.builder()
                .productType("EGG")
                .quantity(20)
                .build());

        assertEquals(20, result.getMatchedQuantity());
        assertEquals(0, result.getApprovalRequiredQuantity());
        assertTrue(result.isFullyAllocated());
    }

    // -------------------------------------------------------------
    // TEST 4 — PROTECTED EGGS
    // Customer: 20 eggs. Eligible: 15. Protected: 5.
    // Expected: 15 available, 5 approval required. No protected eggs deducted.
    // -------------------------------------------------------------
    @Test
    void test4_ProtectedEggsRequiresApproval() {
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("EGG-BATCH-AVAIL")
                .batchDate(LocalDate.now().minusDays(1))
                .totalEggs(15)
                .goodEggs(15)
                .status(EggBatchStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .build());

        EggBatch protectedBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EGG-BATCH-PROT")
                .batchDate(LocalDate.now())
                .totalEggs(10)
                .goodEggs(10)
                .status(EggBatchStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Breeding pair collection")
                .build());

        AllocationResult result = allocationService.allocateEggs(AllocationRequest.builder()
                .productType("EGG")
                .quantity(20)
                .build());

        assertEquals(15, result.getMatchedQuantity());
        assertEquals(5, result.getApprovalRequiredQuantity());

        // Create approval request for 5 protected eggs
        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("EGG")
                .requestedQuantity(20)
                .eligibleQuantity(15)
                .protectedQuantity(5)
                .items(result.getProtectedItems())
                .build(), ownerA.getEmail());

        assertNotNull(approvalResp.getId());
        assertEquals(SaleApprovalStatus.PENDING, approvalResp.getStatus());

        // Verify protected batch has NOT been deducted yet
        EggBatch refreshed = eggBatchRepository.findById(protectedBatch.getId()).orElseThrow();
        assertEquals(10, refreshed.getGoodEggs());
        assertEquals(0, refreshed.getSelectedForSale());
    }

    // -------------------------------------------------------------
    // TEST 5 — PROTECTED CHICK
    // Customer: 5 chicks. Eligible: 3. Protected: 2.
    // Expected: Preserves exact chick IDs.
    // -------------------------------------------------------------
    @Test
    void test5_ProtectedChickPreservesIndividualIds() {
        for (int i = 1; i <= 3; i++) {
            chickenRepository.save(Chicken.builder()
                    .chickenCode("CHK-CHICK-AVAIL-" + i)
                    .category(ChickenCategory.CHICK)
                    .breed(Breed.COBB_500)
                    .gender(Gender.FEMALE)
                    .dateOfBirth(LocalDate.now().minusDays(15))
                    .status(ChickenStatus.ACTIVE)
                    .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                    .build());
        }

        Chicken chickP1 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-CHICK-00021")
                .category(ChickenCategory.CHICK)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(15))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Breeding chick")
                .build());

        Chicken chickP2 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-CHICK-00024")
                .category(ChickenCategory.CHICK)
                .breed(Breed.COBB_500)
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusDays(15))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Breeding chick")
                .build());

        AllocationResult result = allocationService.allocateChicks(AllocationRequest.builder()
                .productType("CHICK")
                .quantity(5)
                .build());

        assertEquals(3, result.getMatchedQuantity());
        assertEquals(2, result.getApprovalRequiredQuantity());

        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("CHICK")
                .requestedQuantity(5)
                .eligibleQuantity(3)
                .protectedQuantity(2)
                .items(result.getProtectedItems())
                .build(), ownerA.getEmail());

        // Verify exact chick IDs preserved in sourceDetails and itemsJson
        assertTrue(approvalResp.getSourceDetails().contains("CHK-CHICK-00021"));
        assertTrue(approvalResp.getSourceDetails().contains("CHK-CHICK-00024"));
        assertEquals(SaleApprovalDepartment.CHICK_GROWTH, approvalResp.getDepartment());
    }

    // -------------------------------------------------------------
    // TEST 6 — APPROVE
    // Worker/Manager approves: 5 protected eggs.
    // Expected: status APPROVED, inventory reserved for this sale only.
    // -------------------------------------------------------------
    @Test
    void test6_ApproveReservesInventory() {
        EggBatch protectedBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EGG-BATCH-RESERVE")
                .batchDate(LocalDate.now())
                .totalEggs(10)
                .goodEggs(10)
                .status(EggBatchStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Breeding hen eggs")
                .build());

        AllocatedItem item = AllocatedItem.builder()
                .referenceId(protectedBatch.getId())
                .itemType(ItemType.EGG_BATCH)
                .quantity(5)
                .code(protectedBatch.getBatchCode())
                .build();

        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("EGG")
                .requestedQuantity(5)
                .eligibleQuantity(0)
                .protectedQuantity(5)
                .items(List.of(item))
                .build(), ownerA.getEmail());

        // Approve request
        SaleApprovalResponse approved = approvalService.approveRequest(
                approvalResp.getId(),
                new SaleApprovalDecisionRequest("Authorized exception for VIP customer"),
                ownerA.getEmail()
        );

        assertEquals(SaleApprovalStatus.APPROVED, approved.getStatus());

        // Inventory check: 5 eggs reserved in batch, but underlying batch eligibility remains NOT_FOR_SALE!
        EggBatch refreshed = eggBatchRepository.findById(protectedBatch.getId()).orElseThrow();
        assertEquals(5, refreshed.getSelectedForSale());
        assertEquals(SaleEligibility.NOT_FOR_SALE, refreshed.getSaleEligibility());
    }

    // -------------------------------------------------------------
    // TEST 7 — REJECT
    // Worker/Manager rejects. Expected: Status REJECTED, no deduction, remains NOT_FOR_SALE.
    // -------------------------------------------------------------
    @Test
    void test7_RejectLeavesInventoryProtected() {
        Chicken protectedBird = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-REJECT-01")
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(100))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Core breeder")
                .build());

        AllocatedItem item = AllocatedItem.builder()
                .referenceId(protectedBird.getId())
                .itemType(ItemType.CHICKEN)
                .quantity(1)
                .code(protectedBird.getChickenCode())
                .build();

        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("CHICKEN")
                .requestedQuantity(1)
                .eligibleQuantity(0)
                .protectedQuantity(1)
                .items(List.of(item))
                .build(), ownerA.getEmail());

        SaleApprovalResponse rejected = approvalService.rejectRequest(
                approvalResp.getId(),
                new SaleApprovalDecisionRequest("Protected breeding hen cannot be sold."),
                ownerA.getEmail()
        );

        assertEquals(SaleApprovalStatus.REJECTED, rejected.getStatus());
        assertEquals("Protected breeding hen cannot be sold.", rejected.getDecisionReason());

        // Underlying bird remains NOT_FOR_SALE and ACTIVE
        Chicken refreshed = chickenRepository.findById(protectedBird.getId()).orElseThrow();
        assertEquals(SaleEligibility.NOT_FOR_SALE, refreshed.getSaleEligibility());
        assertEquals(ChickenStatus.ACTIVE, refreshed.getStatus());
    }

    // -------------------------------------------------------------
    // TEST 8 — UNAUTHORIZED USER
    // Ordinary worker in Farm A attempts to approve. Expected: 403 / AccessDeniedException.
    // -------------------------------------------------------------
    @Test
    void test8_UnauthorizedWorkerCannotApprove() {
        Chicken protectedBird = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-UNAUTH-01")
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(100))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        AllocatedItem item = AllocatedItem.builder()
                .referenceId(protectedBird.getId())
                .itemType(ItemType.CHICKEN)
                .quantity(1)
                .code(protectedBird.getChickenCode())
                .build();

        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("CHICKEN")
                .requestedQuantity(1)
                .eligibleQuantity(0)
                .protectedQuantity(1)
                .items(List.of(item))
                .build(), ownerA.getEmail());

        // workerA attempts to approve
        assertThrows(AccessDeniedException.class, () -> {
            approvalService.approveRequest(
                    approvalResp.getId(),
                    new SaleApprovalDecisionRequest("Worker approval attempt"),
                    workerA.getEmail()
            );
        });

        // Verify status remains PENDING
        SaleApprovalRequest req = approvalRequestRepository.findById(approvalResp.getId()).orElseThrow();
        assertEquals(SaleApprovalStatus.PENDING, req.getStatus());
    }

    // -------------------------------------------------------------
    // TEST 9 — CROSS-FARM
    // User from Farm B attempts to approve Farm A request. Expected: AccessDeniedException.
    // -------------------------------------------------------------
    @Test
    void test9_CrossFarmApprovalBlocked() {
        Chicken bird = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-CROSS-01")
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(100))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("CHICKEN")
                .requestedQuantity(1)
                .eligibleQuantity(0)
                .protectedQuantity(1)
                .items(List.of(AllocatedItem.builder().referenceId(bird.getId()).itemType(ItemType.CHICKEN).quantity(1).build()))
                .build(), ownerA.getEmail());

        // ownerB from Farm B attempts to approve Farm A request
        assertThrows(AccessDeniedException.class, () -> {
            approvalService.approveRequest(
                    approvalResp.getId(),
                    new SaleApprovalDecisionRequest("Owner B attempting Farm A approval"),
                    ownerB.getEmail()
            );
        });
    }

    // -------------------------------------------------------------
    // TEST 10 — DOUBLE APPROVAL
    // Approve already-approved request. Expected: ValidationException.
    // -------------------------------------------------------------
    @Test
    void test10_DoubleApprovalBlocked() {
        Chicken bird = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-DOUBLE-01")
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(100))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("CHICKEN")
                .requestedQuantity(1)
                .eligibleQuantity(0)
                .protectedQuantity(1)
                .items(List.of(AllocatedItem.builder().referenceId(bird.getId()).itemType(ItemType.CHICKEN).quantity(1).build()))
                .build(), ownerA.getEmail());

        // First approval succeeds
        approvalService.approveRequest(approvalResp.getId(), new SaleApprovalDecisionRequest("First OK"), ownerA.getEmail());

        // Second approval attempt fails
        assertThrows(ValidationException.class, () -> {
            approvalService.approveRequest(approvalResp.getId(), new SaleApprovalDecisionRequest("Second OK"), ownerA.getEmail());
        });
    }

    // -------------------------------------------------------------
    // TEST 11 — INVENTORY CHANGED
    // Request created for egg batch. Before approval, eggs are consumed. Approval blocked.
    // -------------------------------------------------------------
    @Test
    void test11_InventoryChangedBlocksApproval() {
        EggBatch batch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EGG-DEPLETED-BATCH")
                .batchDate(LocalDate.now())
                .totalEggs(5)
                .goodEggs(5)
                .status(EggBatchStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        SaleApprovalResponse approvalResp = approvalService.createApprovalRequest(SaleApprovalCreateRequest.builder()
                .farmId(farmA.getId())
                .customerId(customer.getId())
                .customerName(customer.getCustomerName())
                .productType("EGG")
                .requestedQuantity(5)
                .eligibleQuantity(0)
                .protectedQuantity(5)
                .items(List.of(AllocatedItem.builder().referenceId(batch.getId()).itemType(ItemType.EGG_BATCH).quantity(5).build()))
                .build(), ownerA.getEmail());

        // Simulate inventory change: 4 eggs damaged/used, only 1 good egg remains
        batch.setGoodEggs(1);
        eggBatchRepository.save(batch);

        // Attempting to approve must fail because 5 eggs are no longer available
        assertThrows(ValidationException.class, () -> {
            approvalService.approveRequest(approvalResp.getId(), new SaleApprovalDecisionRequest("Approve"), ownerA.getEmail());
        });
    }

    // -------------------------------------------------------------
    // TEST 12 — PROTECTED HEN DIRECT SALE BLOCKED
    // Hen NOT FOR SALE. Customer requests that hen directly in sale order.
    // Expected: Direct sale blocked without approved reservation.
    // -------------------------------------------------------------
    @Test
    void test12_ProtectedHenDirectSaleBlocked() {
        Chicken hen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-HEN-PROT")
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(150))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Breeding stock")
                .build());

        SalesOrderRequest orderRequest = SalesOrderRequest.builder()
                .orderNumber("SO-PROT-HEN-01")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .chickenIds(List.of(hen.getId()))
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .build();

        assertThrows(ValidationException.class, () -> {
            salesService.createSalesOrder(orderRequest);
        });
    }

    // -------------------------------------------------------------
    // TEST 13 — PROTECTED ROOSTER DIRECT SALE BLOCKED
    // Rooster NOT FOR SALE. Customer requests exact rooster.
    // Expected: Direct sale blocked without approval.
    // -------------------------------------------------------------
    @Test
    void test13_ProtectedRoosterDirectSaleBlocked() {
        Chicken rooster = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000002")
                .category(ChickenCategory.ROOSTER)
                .breed(Breed.ASEEL)
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusDays(200))
                .status(ChickenStatus.ACTIVE)
                .weight(2.5)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Primary flock sire")
                .build());

        SalesOrderRequest orderRequest = SalesOrderRequest.builder()
                .orderNumber("SO-PROT-ROOSTER-01")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .chickenIds(List.of(rooster.getId()))
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .build();

        assertThrows(ValidationException.class, () -> {
            salesService.createSalesOrder(orderRequest);
        });
    }

    // -------------------------------------------------------------
    // TEST 14 — PROTECTED HEN DOWNSTREAM INHERITANCE
    // Hen marked NOT FOR SALE. Derived egg batches inherit NOT_FOR_SALE.
    // Sales smart allocation excludes them automatically.
    // -------------------------------------------------------------
    @Test
    void test14_ProtectedHenDownstreamExcludedAutomatically() {
        Chicken breederHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-BREEDER-HEN")
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(180))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .saleEligibilityReason("Foundation genetic stock")
                .build());

        // Egg batch produced by this hen with inherited protection
        eggBatchRepository.save(EggBatch.builder()
                .batchCode("BATCH-DOWNSTREAM-PROT")
                .batchDate(LocalDate.now())
                .sourceHen(breederHen)
                .totalEggs(20)
                .goodEggs(20)
                .status(EggBatchStatus.ACTIVE)
                .saleEligibility(breederHen.getSaleEligibility())
                .saleEligibilityReason("Inherited from mother " + breederHen.getChickenCode())
                .build());

        // Request 10 eggs via allocation
        AllocationResult result = allocationService.allocateEggs(AllocationRequest.builder()
                .productType("EGG")
                .quantity(10)
                .build());

        // Because batch is NOT_FOR_SALE, matched available eggs must be 0 and approval required must be 10
        assertEquals(0, result.getMatchedQuantity());
        assertEquals(10, result.getApprovalRequiredQuantity());
        assertFalse(result.getItems().stream().anyMatch(i -> i.getQuantity() > 0));
        assertEquals(1, result.getProtectedItems().size());
        assertEquals(10, result.getProtectedItems().get(0).getQuantity());
    }
}
