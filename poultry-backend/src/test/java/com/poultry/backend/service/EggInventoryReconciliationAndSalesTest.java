package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import com.poultry.backend.service.impl.SalesServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
class EggInventoryReconciliationAndSalesTest {

    @Autowired
    private SalesServiceImpl salesService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private IncubatorBatchRepository incubatorBatchRepository;

    @Autowired
    private SalesOrderRepository salesOrderRepository;

    @Autowired
    private SalesOrderItemRepository salesOrderItemRepository;

    private Customer testCustomer;
    private Chicken testHen;

    @BeforeEach
    void setUp() {
        salesOrderItemRepository.deleteAll();
        salesOrderRepository.deleteAll();
        incubatorBatchRepository.deleteAll();
        eggBatchRepository.deleteAll();
        eggRecordRepository.deleteAll();
        chickenRepository.deleteAll();
        customerRepository.deleteAll();

        testCustomer = customerRepository.save(Customer.builder()
                .customerCode("CUST-EGG-TEST")
                .customerName("Egg Inventory QA")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build());

        testHen = chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-TEST-01")
                .name("Layer Hen 1")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.LAYER)
                .dateOfBirth(LocalDate.now().minusMonths(8))
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());
    }

    @Test
    @DisplayName("TEST 1 & TEST 2: Available eggs = 2 -> Sell 1 -> 1 remaining -> Sell 1 -> 0 remaining")
    void testSequentialEggSales() {
        // Collect 2 good eggs
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(2)
                .damagedEggs(0)
                .build());

        assertEquals(2, salesService.getEggInventory().getAvailableEggs());

        // Sell 1 egg
        SalesOrderRequest sale1 = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-EGG-01")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(1.0)
                                .unitPrice(7.0)
                                .build()
                ))
                .build();
        salesService.createSalesOrder(sale1);

        // TEST 1 Verification: Available eggs = 1
        assertEquals(1, salesService.getEggInventory().getAvailableEggs(), "Available eggs must become 1 after selling 1");
        assertEquals(1, salesService.getEggInventory().getSoldEggs(), "Sold eggs must be 1");

        // Sell the remaining 1 egg
        SalesOrderRequest sale2 = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-EGG-02")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(1.0)
                                .unitPrice(7.0)
                                .build()
                ))
                .build();
        salesService.createSalesOrder(sale2);

        // TEST 2 Verification: Available eggs = 0
        assertEquals(0, salesService.getEggInventory().getAvailableEggs(), "Available eggs must become 0 after selling second egg");
        assertEquals(2, salesService.getEggInventory().getSoldEggs(), "Sold eggs must be 2");
    }

    private IncubatorBatch createIncubatorBatch(String code, int eggsKept, IncubatorStatus status, LocalDate henLeftDate) {
        EggBatch batch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-" + code)
                .batchDate(LocalDate.now().minusDays(5))
                .totalEggs(eggsKept)
                .goodEggs(eggsKept)
                .damagedEggs(0)
                .selectedForHatching(eggsKept)
                .status(EggBatchStatus.INCUBATING)
                .purpose(EggPurpose.HATCHING)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        return incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode(code)
                .eggBatch(batch)
                .startDate(LocalDate.now().minusDays(5))
                .expectedHatchDate(LocalDate.now().plusDays(16))
                .status(status)
                .eggsKeptForHatching(eggsKept)
                .henLeftDate(henLeftDate)
                .build());
    }

    @Test
    @DisplayName("TEST 3: Available eggs = 0 -> Try selling 1 -> Expected: rejected")
    void testSellWhenZeroAvailable() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(1)
                .damagedEggs(0)
                .build());

        // Put that egg in an active hatching batch
        createIncubatorBatch("HB-TEST-01", 1, IncubatorStatus.ACTIVE, null);

        assertEquals(0, salesService.getEggInventory().getAvailableEggs());

        SalesOrderRequest failSale = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-EGG-REJECT-0")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(1.0)
                                .unitPrice(7.0)
                                .build()
                ))
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> salesService.createSalesOrder(failSale));
        assertEquals("Only 0 undamaged eggs are currently available for sale.", ex.getMessage());
    }

    @Test
    @DisplayName("TEST 4: Available eggs = 2 -> Try selling 3 -> Expected: rejected")
    void testSellExceedingAvailable() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(2)
                .damagedEggs(0)
                .build());

        assertEquals(2, salesService.getEggInventory().getAvailableEggs());

        SalesOrderRequest excessiveSale = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-EGG-REJECT-3")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(3.0)
                                .unitPrice(7.0)
                                .build()
                ))
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> salesService.createSalesOrder(excessiveSale));
        assertEquals("Only 2 undamaged eggs are currently available for sale.", ex.getMessage());
    }

    @Test
    @DisplayName("TEST 5: Damaged eggs exist -> Damaged eggs NOT included in sellable count")
    void testDamagedEggsExcluded() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(5)
                .damagedEggs(3)
                .build());

        EggInventoryResponse inv = salesService.getEggInventory();
        assertEquals(5, inv.getTotalCollectedEggs());
        assertEquals(3, inv.getDamagedEggs());
        assertEquals(2, inv.getAvailableEggs(), "Available eggs must be 5 - 3 = 2");
    }

    @Test
    @DisplayName("TEST 6: Eggs reserved for hatching -> Reserved eggs NOT included")
    void testHatchingEggsExcluded() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(10)
                .damagedEggs(0)
                .build());

        createIncubatorBatch("HB-ACTIVE-01", 7, IncubatorStatus.ACTIVE, null);

        EggInventoryResponse inv = salesService.getEggInventory();
        assertEquals(3, inv.getAvailableEggs(), "Available eggs must be 10 - 7 = 3");
    }

    @Test
    @DisplayName("TEST 7: Abandoned/transferred hatching batch -> Same eggs NOT deducted twice")
    void testAbandonedHatchingBatchNotDoubleDeducted() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(10)
                .damagedEggs(0)
                .build());

        // Batch 1: abandoned (hen left)
        createIncubatorBatch("HB-ABANDONED-01", 5, IncubatorStatus.COMPLETED, LocalDate.now().minusDays(10));

        // Batch 2: active batch receiving the eggs
        createIncubatorBatch("HB-ACTIVE-02", 5, IncubatorStatus.ACTIVE, null);

        EggInventoryResponse inv = salesService.getEggInventory();
        // Only active batch (5) should be deducted, not 5 + 5 = 10
        assertEquals(5, inv.getAvailableEggs(), "Only effective active batch should deduct eggs");
    }

    @Test
    @DisplayName("TEST 8: Existing completed egg sale -> Appears exactly once in Sales History")
    void testSalesHistorySingleRecord() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(5)
                .damagedEggs(0)
                .build());

        SalesOrderRequest sale = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-HIST-01")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(1.0)
                                .unitPrice(7.0)
                                .build()
                ))
                .build();
        salesService.createSalesOrder(sale);

        var orders = salesOrderRepository.findAll();
        long matching = orders.stream().filter(o -> "ORD-HIST-01".equals(o.getOrderNumber())).count();
        assertEquals(1, matching, "Sale must appear exactly once in sales history");
    }

    @Test
    @DisplayName("TEST 9: Successful egg sale -> Sales History +1, Inventory -sold quantity")
    void testSuccessfulSaleInventorySync() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(4)
                .damagedEggs(0)
                .build());

        int initialOrders = salesOrderRepository.findAll().size();
        assertEquals(4, salesService.getEggInventory().getAvailableEggs());

        SalesOrderRequest sale = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-HIST-02")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(2.0)
                                .unitPrice(7.0)
                                .build()
                ))
                .build();
        salesService.createSalesOrder(sale);

        int updatedOrders = salesOrderRepository.findAll().size();
        assertEquals(initialOrders + 1, updatedOrders, "Sales history must have +1 transaction");
        assertEquals(2, salesService.getEggInventory().getAvailableEggs(), "Inventory must reduce by sold quantity (4 - 2 = 2)");
        assertEquals(2, salesService.getEggInventory().getSoldEggs());
    }

    @Test
    @DisplayName("TEST 10: Repeated query / refresh -> Same inventory count, no duplicate deduction")
    void testRepeatedInventoryQuery() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(5)
                .damagedEggs(0)
                .build());

        SalesOrderRequest sale = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-REPEAT-01")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(1.0)
                                .unitPrice(7.0)
                                .build()
                ))
                .build();
        salesService.createSalesOrder(sale);

        // Multiple calls must return identical authoritative count
        for (int i = 0; i < 5; i++) {
            assertEquals(4, salesService.getEggInventory().getAvailableEggs());
            assertEquals(1, salesService.getEggInventory().getSoldEggs());
        }
    }

    @Test
    @DisplayName("TEST 11: Zero-price egg sale -> Still reduces inventory")
    void testZeroPriceEggSaleReducesInventory() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(2)
                .damagedEggs(0)
                .build());

        assertEquals(2, salesService.getEggInventory().getAvailableEggs());

        SalesOrderRequest zeroPriceSale = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-ZERO-PRICE")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .quantity(1.0)
                                .unitPrice(0.0)
                                .build()
                ))
                .build();
        salesService.createSalesOrder(zeroPriceSale);

        assertEquals(1, salesService.getEggInventory().getAvailableEggs(), "Available eggs must decrease even for 0-price sale");
        assertEquals(1, salesService.getEggInventory().getSoldEggs());
    }

    @Test
    @DisplayName("TEST 12: Reconciliation executed twice -> Second execution makes no additional inventory change (Idempotent)")
    void testReconciliationIdempotency() {
        // Collect 2 good eggs
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(2)
                .damagedEggs(0)
                .build());

        // Create legacy unitemized egg sale (similar to ORD-111918)
        SalesOrder legacyOrder = salesOrderRepository.save(SalesOrder.builder()
                .orderNumber("ORD-LEGACY-01")
                .customer(testCustomer)
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .remarks("Egg Sale (1 egg)")
                .subtotal(0.0)
                .totalAmount(0.0)
                .amountPaid(7.0)
                .balanceAmount(0.0)
                .build());

        // First reconciliation
        salesService.reconcileLegacyEggSales();

        assertEquals(1, salesService.getEggInventory().getAvailableEggs());
        assertEquals(1, salesService.getEggInventory().getSoldEggs());

        // Verify item was created
        SalesOrder refreshed1 = salesOrderRepository.findById(legacyOrder.getId()).orElseThrow();
        assertEquals(1, refreshed1.getItems().size());
        assertEquals(7.0, refreshed1.getTotalAmount());

        // Second reconciliation run
        salesService.reconcileLegacyEggSales();

        // Must remain exactly identical
        assertEquals(1, salesService.getEggInventory().getAvailableEggs());
        assertEquals(1, salesService.getEggInventory().getSoldEggs());

        SalesOrder refreshed2 = salesOrderRepository.findById(legacyOrder.getId()).orElseThrow();
        assertEquals(1, refreshed2.getItems().size(), "No duplicate item should be added");
        assertEquals(7.0, refreshed2.getTotalAmount());
    }
}
