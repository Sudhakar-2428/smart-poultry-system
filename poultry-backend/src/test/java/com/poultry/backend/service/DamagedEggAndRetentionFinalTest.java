package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DamagedEggAndRetentionFinalTest {

    @Autowired
    private SalesService salesService;

    @Autowired
    private ReportService reportService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private SalesOrderRepository salesOrderRepository;

    private Customer testCustomer;
    private Chicken testHen;

    @BeforeEach
    void setUp() {
        salesOrderRepository.deleteAll();
        eggBatchRepository.deleteAll();
        eggRecordRepository.deleteAll();
        chickenRepository.deleteAll();
        customerRepository.deleteAll();

        testCustomer = customerRepository.save(Customer.builder()
                .customerCode("CUST-001")
                .customerName("Retail Buyer")
                .phoneNumber("9876543210")
                .email("retail@example.com")
                .address("Market Stall 4")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build());

        testHen = chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-001")
                .breed(Breed.ASEEL)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .build());
    }

    @Test
    @DisplayName("Damaged eggs must be tracked separately and never counted in Available Good Eggs")
    void testDamagedEggsSeparatedFromGoodEggs() {
        // Collect 10 eggs total: 7 good eggs, 3 damaged eggs
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(10)
                .damagedEggs(3)
                .build());

        EggInventoryResponse inv = salesService.getEggInventory();
        assertNotNull(inv);
        assertEquals(7, inv.getAvailableEggs(), "Available good eggs should be 7");
        assertEquals(3, inv.getDamagedEggs(), "Damaged eggs should be 3");
        assertEquals(3, inv.getAvailableDamagedEggs(), "Available damaged eggs should be 3");
        assertEquals(0, inv.getSoldEggs(), "Sold eggs should be 0");
        assertEquals(0, inv.getSoldDamagedEggs(), "Sold damaged eggs should be 0");

        Map<String, Long> summary = salesService.getSellableInventorySummary();
        assertEquals(7L, summary.get("EGG"), "Summary EGG count should be 7");
        assertEquals(3L, summary.get("DAMAGED_EGG"), "Summary DAMAGED_EGG count should be 3");
    }

    @Test
    @DisplayName("Selling damaged egg reduces damaged inventory without touching good eggs or hatching")
    void testSellDamagedEggWorkflow() {
        // Collect 5 eggs: 2 good, 3 damaged
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(5)
                .damagedEggs(3)
                .build());

        // Dispatch 1 damaged egg clearance sale
        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("ORD-DAM-001")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.DAMAGED_EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .amountPaid(3.50)
                .remarks("Clearance 1 damaged egg")
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.DAMAGED_EGG)
                        .quantity(1.0)
                        .unitPrice(3.50)
                        .remarks("Condition: DAMAGED")
                        .build()))
                .build();

        SalesOrderResponse order = salesService.createSalesOrder(request);
        assertNotNull(order);
        assertEquals(SaleType.DAMAGED_EGG, order.getSaleType());
        assertEquals(3.50, order.getTotalAmount(), 0.001);

        // Verify inventory after sale
        EggInventoryResponse inv = salesService.getEggInventory();
        assertEquals(2, inv.getAvailableEggs(), "Good eggs must remain unchanged at 2");
        assertEquals(2, inv.getAvailableDamagedEggs(), "Damaged eggs must decrease from 3 to 2");
        assertEquals(1, inv.getSoldDamagedEggs(), "Sold damaged eggs must be 1");
        assertEquals(0, inv.getSoldEggs(), "Sold good eggs must remain 0");
    }

    @Test
    @DisplayName("Cannot sell more damaged eggs than currently available in inventory")
    void testCannotOverSellDamagedEggs() {
        eggRecordRepository.save(EggRecord.builder()
                .hen(testHen)
                .recordDate(LocalDate.now())
                .numberOfEggs(5)
                .damagedEggs(2)
                .build());

        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("ORD-DAM-OVER")
                .customerId(testCustomer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.DAMAGED_EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .amountPaid(10.50)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.DAMAGED_EGG)
                        .quantity(3.0)
                        .unitPrice(3.50)
                        .remarks("Condition: DAMAGED")
                        .build()))
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> salesService.createSalesOrder(request));
        assertTrue(ex.getMessage().contains("damaged eggs are currently available"));
    }

    @Test
    @DisplayName("Database Retention: Scheduled cleanup purges only records older than 1 year")
    void testRetentionCleanupOlderThanOneYear() {
        LocalDate today = LocalDate.now();

        // 1. Order from 14 months ago (> 1 year)
        salesOrderRepository.save(SalesOrder.builder()
                .orderNumber("ORD-EXPIRED-01")
                .customer(testCustomer)
                .orderDate(today.minusMonths(14))
                .saleType(SaleType.CHICKEN)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .totalAmount(100.0)
                .subtotal(100.0)
                .build());

        // 2. Order from 6 months ago (< 1 year)
        salesOrderRepository.save(SalesOrder.builder()
                .orderNumber("ORD-VALID-6M")
                .customer(testCustomer)
                .orderDate(today.minusMonths(6))
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .totalAmount(50.0)
                .subtotal(50.0)
                .build());

        // 3. Order from today
        salesOrderRepository.save(SalesOrder.builder()
                .orderNumber("ORD-TODAY")
                .customer(testCustomer)
                .orderDate(today)
                .saleType(SaleType.DAMAGED_EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .totalAmount(7.0)
                .subtotal(7.0)
                .build());

        assertEquals(3, salesOrderRepository.count());

        // Run retention cleanup
        LocalDate cutoff = today.minusYears(1);
        int purged = salesService.cleanupExpiredSalesRecords(cutoff);

        assertEquals(1, purged, "Exactly 1 expired record older than 1 year should be purged");
        assertEquals(2, salesOrderRepository.count(), "2 records newer than 1 year must remain in DB");
        assertFalse(salesOrderRepository.existsByOrderNumber("ORD-EXPIRED-01"));
        assertTrue(salesOrderRepository.existsByOrderNumber("ORD-VALID-6M"));
        assertTrue(salesOrderRepository.existsByOrderNumber("ORD-TODAY"));
    }

    @Test
    @DisplayName("Report date range validation: maximum 1 month allowed per report")
    void testReportRangeValidationMaxOneMonth() {
        LocalDate today = LocalDate.now();

        // Valid report: 20 days
        assertDoesNotThrow(() -> reportService.getSalesReport("custom", today.minusDays(20), today));

        // Invalid report: 45 days (> 1 month)
        ValidationException ex = assertThrows(ValidationException.class, () ->
                reportService.getSalesReport("custom", today.minusDays(45), today));
        assertEquals("Report date range cannot exceed 1 month.", ex.getMessage());
    }
}
