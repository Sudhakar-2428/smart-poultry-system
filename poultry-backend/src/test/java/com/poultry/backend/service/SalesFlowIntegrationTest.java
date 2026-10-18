package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SalesFlowIntegrationTest {

    @Autowired
    private SalesService salesService;

    @Autowired
    private InventoryAllocationService allocationService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private SalesOrderRepository salesOrderRepository;

    private Customer testCustomer;
    private Chicken chicken1;
    private Chicken chicken2;
    private Chicken chicken3;

    @BeforeEach
    void setUp() {
        salesOrderRepository.deleteAll();
        chickenRepository.deleteAll();
        customerRepository.deleteAll();
        eggRecordRepository.deleteAll();

        testCustomer = customerRepository.save(Customer.builder()
                .customerCode("CUST-FLOW-01")
                .customerName("Flow Test Customer")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build());

        chicken1 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000001")
                .name("Layer Hen 1")
                .breed(Breed.COBB_500)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(120))
                .status(ChickenStatus.ACTIVE)
                .weight(1.8)
                .build());

        chicken2 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000002")
                .name("Layer Hen 2")
                .breed(Breed.COBB_500)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusDays(120))
                .status(ChickenStatus.ACTIVE)
                .weight(1.9)
                .build());

        chicken3 = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000003")
                .name("Broiler 1")
                .breed(Breed.ROSS_308)
                .category(ChickenCategory.BROILER)
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusDays(90))
                .status(ChickenStatus.ACTIVE)
                .weight(2.4)
                .build());
    }

    @Test
    void testBulkChickenSale_AtomicStatusTransitionAndDisappearance() {
        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("SO-BULK-CHK-100")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .chickenIds(List.of(chicken1.getId(), chicken2.getId()))
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.CHICKEN)
                        .unitPrice(250.0)
                        .quantity(2.0)
                        .build()))
                .amountPaid(500.0)
                .build();

        SalesOrderResponse response = salesService.createSalesOrder(request);

        assertNotNull(response);
        assertEquals(2, response.getItems().size());
        assertEquals(500.0, response.getTotalAmount());

        // Verify chicken statuses transitioned to SOLD
        Chicken updated1 = chickenRepository.findById(chicken1.getId()).orElseThrow();
        Chicken updated2 = chickenRepository.findById(chicken2.getId()).orElseThrow();
        Chicken updated3 = chickenRepository.findById(chicken3.getId()).orElseThrow();

        assertEquals(ChickenStatus.SOLD, updated1.getStatus());
        assertEquals(ChickenStatus.SOLD, updated2.getStatus());
        assertEquals(ChickenStatus.ACTIVE, updated3.getStatus()); // Untouched

        // Verify active chicken filter excludes sold chickens
        List<Chicken> activeChickens = chickenRepository.findAll().stream()
                .filter(c -> c.getStatus() == ChickenStatus.ACTIVE)
                .toList();

        assertEquals(1, activeChickens.size());
        assertEquals("CHK-000003", activeChickens.get(0).getChickenCode());
    }

    @Test
    void testEggSaleFlow_AvailableInventoryValidationAndTraceability() {
        // Record egg collection: Hen 1 collected 9 (8 good, 1 damaged), Hen 2 collected 10 (9 good, 1 damaged) -> total 17 good eggs
        eggRecordRepository.save(EggRecord.builder()
                .hen(chicken1)
                .recordDate(LocalDate.now().minusDays(1))
                .numberOfEggs(9)
                .damagedEggs(1)
                .build());

        eggRecordRepository.save(EggRecord.builder()
                .hen(chicken2)
                .recordDate(LocalDate.now())
                .numberOfEggs(10)
                .damagedEggs(1)
                .build());

        EggInventoryResponse inv = salesService.getEggInventory();
        assertEquals(17, inv.getAvailableEggs());
        assertEquals(2, inv.getDamagedEggs());

        // Attempt egg sale exceeding available eggs (e.g. 25 eggs)
        SalesOrderRequest failRequest = SalesOrderRequest.builder()
                .orderNumber("SO-EGG-FAIL-EXCEED")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.UPI)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.EGG_BATCH)
                        .quantity(25.0)
                        .unitPrice(7.0)
                        .build()))
                .build();

        assertThrows(ValidationException.class, () -> salesService.createSalesOrder(failRequest));

        // Perform valid egg sale (10 eggs @ Rs. 7)
        SalesOrderRequest validRequest = SalesOrderRequest.builder()
                .orderNumber("SO-EGG-SUCCESS-01")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.UPI)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.EGG_BATCH)
                        .quantity(10.0)
                        .unitPrice(7.0)
                        .build()))
                .amountPaid(70.0)
                .build();

        SalesOrderResponse response = salesService.createSalesOrder(validRequest);
        assertNotNull(response);
        assertEquals(70.0, response.getTotalAmount());
        assertNotNull(response.getItems().get(0).getEggSourceAllocation());

        // Check updated inventory: 17 - 10 = 7 available eggs
        EggInventoryResponse updatedInv = salesService.getEggInventory();
        assertEquals(7, updatedInv.getAvailableEggs());
        assertEquals(10, updatedInv.getSoldEggs());
    }

    @Test
    void testDuplicateChickenIds_Rejected() {
        // Attempt sale with duplicate chicken ID in chickenIds list
        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("SO-DUP-CHK-01")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .chickenIds(List.of(chicken1.getId(), chicken1.getId()))
                .amountPaid(500.0)
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> salesService.createSalesOrder(request));
        assertTrue(ex.getMessage().contains("Duplicate chicken IDs detected"));
    }

    @Test
    void testAlreadySoldChicken_Rejected() {
        // Mark chicken1 as sold first
        chicken1.setStatus(ChickenStatus.SOLD);
        chickenRepository.save(chicken1);

        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("SO-ALREADY-SOLD")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .chickenIds(List.of(chicken1.getId()))
                .amountPaid(250.0)
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> salesService.createSalesOrder(request));
        assertTrue(ex.getMessage().contains("already been sold"));
    }

    @Test
    void testAutoAllocation_ChickensAndChicks() {
        // 1. Allocate Chickens (quantity 2 out of 3 available: 2 layers + 1 broiler)
        SalesAllocationDTOs.AllocationRequest chkReq = SalesAllocationDTOs.AllocationRequest.builder()
                .productType("CHICKEN")
                .quantity(2)
                .build();
        SalesAllocationDTOs.AllocationResult chkResult = allocationService.allocateChickens(chkReq);
        assertNotNull(chkResult);
        assertEquals(2, chkResult.getMatchedQuantity());
        assertEquals(2, chkResult.getItems().size());
        assertTrue(chkResult.isFullyAllocated());

        // 2. Create a chick and allocate chick
        Chicken chick = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-CHICK-01")
                .name("Day Old Chick 1")
                .breed(Breed.COBB_500)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now().minusDays(5))
                .status(ChickenStatus.ACTIVE)
                .build());

        SalesAllocationDTOs.AllocationRequest chickReq = SalesAllocationDTOs.AllocationRequest.builder()
                .productType("CHICK")
                .quantity(1)
                .build();
        SalesAllocationDTOs.AllocationResult chickResult = allocationService.allocateChicks(chickReq);
        assertNotNull(chickResult);
        assertEquals(1, chickResult.getMatchedQuantity());
        assertEquals(chick.getId(), chickResult.getItems().get(0).getReferenceId());

        // 3. Sell the allocated chick preserving its ID
        SalesOrderRequest chickSaleReq = SalesOrderRequest.builder()
                .orderNumber("SO-CHICK-TRACE-01")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .paymentMethod(PaymentMethod.UPI)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .chickenIds(List.of(chick.getId()))
                .amountPaid(45.0)
                .build();

        SalesOrderResponse chickSaleResp = salesService.createSalesOrder(chickSaleReq);
        assertNotNull(chickSaleResp);
        assertEquals(1, chickSaleResp.getItems().size());

        Chicken updatedChick = chickenRepository.findById(chick.getId()).orElseThrow();
        assertEquals(ChickenStatus.SOLD, updatedChick.getStatus());
    }
}
