package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.dto.SalesAllocationDTOs.*;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class SalesLifecycleAndAnalyticsIntegrationTest {

    @Autowired
    private SalesService salesService;

    @Autowired
    private InventoryAllocationService allocationService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private EggBatchRepository eggBatchRepository;

    @Autowired
    private EggRecordRepository eggRecordRepository;

    @Autowired
    private SalesOrderRepository salesOrderRepository;

    @Autowired
    private SalesOrderItemRepository salesOrderItemRepository;

    @Autowired
    private ChickenTimelineRepository chickenTimelineRepository;

    private Customer customer;
    private Chicken layerHen;
    private Chicken rooster;
    private Chicken chick;
    private EggBatch eggBatch;

    @BeforeEach
    void setUp() {
        salesOrderItemRepository.deleteAll();
        salesOrderRepository.deleteAll();
        chickenTimelineRepository.deleteAll();
        customerRepository.deleteAll();
        chickenRepository.deleteAll();
        eggBatchRepository.deleteAll();
        eggRecordRepository.deleteAll();

        customer = customerRepository.save(Customer.builder()
                .customerCode("CUST-TEST-01")
                .customerName("Farm Fresh Organic")
                .phoneNumber("9998887776")
                .email("fresh@organic.com")
                .customerType(CustomerType.WHOLESALE)
                .status(CustomerStatus.ACTIVE)
                .build());

        layerHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-00100")
                .category(ChickenCategory.LAYER)
                .breed(Breed.COBB_500)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .weight(1.8)
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .purchaseCost(120.0)
                .build());

        rooster = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-00200")
                .category(ChickenCategory.ROOSTER)
                .breed(Breed.ASEEL)
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusMonths(8))
                .weight(2.6)
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .purchaseCost(180.0)
                .build());

        chick = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-00300")
                .category(ChickenCategory.CHICK)
                .breed(Breed.COBB_500)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now().minusWeeks(2))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .build());

        eggBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-TEST-BATCH-01")
                .batchDate(LocalDate.now().minusDays(2))
                .totalEggs(50)
                .goodEggs(50)
                .damagedEggs(0)
                .status(EggBatchStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .build());
    }

    @Test
    void test1_ChickenSaleConfirmation_UpdatesInventoryAndTimeline() {
        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("SO-TEST-CHK-01")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .chickenIds(List.of(layerHen.getId()))
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .amountPaid(350.0)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.CHICKEN)
                        .chickenId(layerHen.getId())
                        .quantity(1.0)
                        .unitPrice(350.0)
                        .build()))
                .build();

        SalesOrderResponse response = salesService.createSalesOrder(request);
        assertNotNull(response);
        assertEquals("SO-TEST-CHK-01", response.getOrderNumber());
        assertEquals(350.0, response.getTotalAmount());
        assertEquals(0.0, response.getBalanceAmount());

        // Verify chicken status is SOLD and date recorded
        Chicken updated = chickenRepository.findById(layerHen.getId()).orElseThrow();
        assertEquals(ChickenStatus.SOLD, updated.getStatus());
        assertEquals(SaleEligibility.SOLD, updated.getSaleEligibility());
        assertEquals(LocalDate.now(), updated.getSaleDate());

        // Verify timeline event logged
        List<ChickenTimelineEvent> events = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(layerHen.getId());
        assertFalse(events.isEmpty());
        assertEquals("COMMERCIAL_SALE", events.get(0).getEventType());
    }

    @Test
    void test2_DoubleSalePrevention_ThrowsValidationException() {
        SalesOrderRequest request1 = SalesOrderRequest.builder()
                .orderNumber("SO-DOUBLE-01")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .chickenIds(List.of(layerHen.getId()))
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .amountPaid(300.0)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.CHICKEN)
                        .chickenId(layerHen.getId())
                        .quantity(1.0)
                        .unitPrice(300.0)
                        .build()))
                .build();

        salesService.createSalesOrder(request1);

        // Second attempt to sell the exact same bird
        SalesOrderRequest request2 = SalesOrderRequest.builder()
                .orderNumber("SO-DOUBLE-02")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .chickenIds(List.of(layerHen.getId()))
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .amountPaid(300.0)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.CHICKEN)
                        .chickenId(layerHen.getId())
                        .quantity(1.0)
                        .unitPrice(300.0)
                        .build()))
                .build();

        assertThrows(ValidationException.class, () -> salesService.createSalesOrder(request2));
    }

    @Test
    void test3_EggSaleConfirmation_DeductsBatchInventory() {
        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("SO-TEST-EGG-01")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.UPI)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .amountPaid(140.0)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.EGG_BATCH)
                        .eggBatchId(eggBatch.getId())
                        .quantity(20.0)
                        .unitPrice(7.0)
                        .build()))
                .build();

        SalesOrderResponse response = salesService.createSalesOrder(request);
        assertNotNull(response);

        // Verify egg batch deducted from 50 to 30
        EggBatch updatedBatch = eggBatchRepository.findById(eggBatch.getId()).orElseThrow();
        assertEquals(30, updatedBatch.getGoodEggs());
        assertEquals(EggBatchStatus.ACTIVE, updatedBatch.getStatus());
    }

    @Test
    void test4_PartialPayment_PreservesBalanceAmount() {
        SalesOrderRequest request = SalesOrderRequest.builder()
                .orderNumber("SO-PARTIAL-01")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .chickenIds(List.of(rooster.getId()))
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PARTIAL)
                .status(SalesOrderStatus.CONFIRMED)
                .amountPaid(200.0)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.CHICKEN)
                        .chickenId(rooster.getId())
                        .quantity(1.0)
                        .unitPrice(500.0)
                        .build()))
                .build();

        SalesOrderResponse response = salesService.createSalesOrder(request);
        assertEquals(500.0, response.getTotalAmount());
        assertEquals(200.0, response.getAmountPaid());
        assertEquals(300.0, response.getBalanceAmount());
        assertEquals(PaymentStatus.PARTIAL, response.getPaymentStatus());
    }

    @Test
    void test5_SellableInventorySummary_ReturnsAccurateCounts() {
        Map<String, Long> summary = salesService.getSellableInventorySummary();
        assertNotNull(summary);
        assertEquals(1L, summary.get("CHICKEN")); // layerHen
        assertEquals(1L, summary.get("ROOSTER")); // rooster
        assertEquals(1L, summary.get("CHICK"));   // chick
        assertTrue(summary.get("EGG") >= 50L);     // 50 eggs from batch
    }

    @Test
    void test6_SalesAnalytics_CalculatesAccurateKPIs() {
        // Complete one chicken sale
        salesService.createSalesOrder(SalesOrderRequest.builder()
                .orderNumber("SO-KPI-01")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.CHICKEN)
                .chickenIds(List.of(layerHen.getId()))
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.COMPLETED)
                .amountPaid(400.0)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.CHICKEN)
                        .chickenId(layerHen.getId())
                        .quantity(1.0)
                        .unitPrice(400.0)
                        .build()))
                .build());

        // Partial egg sale
        salesService.createSalesOrder(SalesOrderRequest.builder()
                .orderNumber("SO-KPI-02")
                .customerId(customer.getId())
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PARTIAL)
                .status(SalesOrderStatus.CONFIRMED)
                .amountPaid(50.0)
                .items(List.of(SalesOrderItemRequest.builder()
                        .itemType(ItemType.EGG_BATCH)
                        .eggBatchId(eggBatch.getId())
                        .quantity(10.0)
                        .unitPrice(10.0)
                        .build()))
                .build());

        SalesAnalyticsResponse analytics = salesService.getSalesAnalytics("today");
        assertNotNull(analytics);
        assertEquals(450.0, analytics.getTotalRevenue()); // 400 + 50 paid
        assertEquals(400.0, analytics.getChickenRevenue());
        assertEquals(50.0, analytics.getEggRevenue());
        assertEquals(50.0, analytics.getPendingPayments()); // 100 - 50 = 50
        assertEquals(1L, analytics.getTotalCustomers());
        assertNotNull(analytics.getChartLabels());
        assertNotNull(analytics.getProductRevenueBreakdown());
    }
}
