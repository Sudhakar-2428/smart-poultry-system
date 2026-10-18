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
class SellableInventoryAccuracyTest {

    @Autowired
    private SalesService salesService;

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
    private BreedingPairRepository breedingPairRepository;

    @Autowired
    private SalesOrderRepository salesOrderRepository;

    private Customer testCustomer;

    @BeforeEach
    void setUp() {
        salesOrderRepository.deleteAll();
        incubatorBatchRepository.deleteAll();
        eggBatchRepository.deleteAll();
        breedingPairRepository.deleteAll();
        chickenRepository.deleteAll();
        eggRecordRepository.deleteAll();
        customerRepository.deleteAll();

        testCustomer = customerRepository.save(Customer.builder()
                .customerCode("CUST-ACC-01")
                .customerName("Inventory Accuracy Tester")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build());
    }

    @Test
    @DisplayName("Sellable Inventory: Excludes dead, sold, reserved, protected birds, and birds in active breeding pairs or brood stages")
    void testChickenSellableAccuracy() {
        // 1. Genuine sellable hen
        Chicken sellableHen = chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-SELL-01")
                .name("Sellable Hen")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .lifecycleStage(HenLifecycleStage.AVAILABLE_FOR_PAIRING)
                .weight(2.2)
                .build());

        // 2. Dead chicken - should be excluded
        chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-DEAD-02")
                .name("Dead Hen")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .status(ChickenStatus.DEAD)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .build());

        // 3. Sold chicken - should be excluded
        chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-SOLD-03")
                .name("Sold Hen")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .status(ChickenStatus.SOLD)
                .saleEligibility(SaleEligibility.SOLD)
                .build());

        // 4. Protected hen (NOT_FOR_SALE) - should be excluded
        Chicken protectedHen = chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-PROT-04")
                .name("Protected Hen")
                .breed(Breed.KADAKNATH)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusMonths(8))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        // 5. Hen in active breeding pair - should be excluded
        Chicken pairedHen = chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-PAIR-05")
                .name("Paired Hen")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusMonths(6))
                .status(ChickenStatus.ACTIVE)
                .lifecycleStage(HenLifecycleStage.PAIRED)
                .build());

        Chicken pairedRooster = chickenRepository.save(Chicken.builder()
                .chickenCode("ROOST-PAIR-06")
                .name("Paired Rooster")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.ROOSTER)
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusMonths(8))
                .status(ChickenStatus.ACTIVE)
                .build());

        BreedingPair pair = breedingPairRepository.save(BreedingPair.builder()
                .pairCode("BP-TEST-01")
                .maleChicken(pairedRooster)
                .femaleChicken(pairedHen)
                .status(PairStatus.ACTIVE)
                .breedingPurpose(BreedingPurpose.NATURAL_BREEDING)
                .startDate(LocalDate.now().minusDays(10))
                .build());

        pairedHen.setPairId(pair.getId());
        pairedRooster.setPairId(pair.getId());
        chickenRepository.save(pairedHen);
        chickenRepository.save(pairedRooster);

        // 6. Hen in egg collection / brooding - should be excluded
        chickenRepository.save(Chicken.builder()
                .chickenCode("HEN-BROOD-07")
                .name("Brooding Hen")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusMonths(7))
                .status(ChickenStatus.ACTIVE)
                .lifecycleStage(HenLifecycleStage.EGG_COLLECTION)
                .build());

        // 7. Genuine sellable rooster
        Chicken sellableRooster = chickenRepository.save(Chicken.builder()
                .chickenCode("ROOST-SELL-08")
                .name("Sellable Rooster")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.ROOSTER)
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusMonths(9))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .weight(3.1)
                .build());

        // 8. Genuine sellable chick
        Chicken sellableChick = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-SELL-09")
                .name("Sellable Chick")
                .breed(Breed.ASEEL)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now().minusDays(20))
                .status(ChickenStatus.ACTIVE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .chickStatus("INDEPENDENT")
                .build());

        // 9. Chick belonging to protected hen - should be excluded
        chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-PROT-10")
                .name("Protected Bloodline Chick")
                .breed(Breed.KADAKNATH)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .dateOfBirth(LocalDate.now().minusDays(15))
                .status(ChickenStatus.ACTIVE)
                .motherId(protectedHen.getId())
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        // Verify Summary
        Map<String, Long> summary = salesService.getSellableInventorySummary();
        assertEquals(1, summary.get("CHICKEN"), "Only 1 hen should be sellable");
        assertEquals(1, summary.get("ROOSTER"), "Only 1 rooster should be sellable");
        assertEquals(1, summary.get("CHICK"), "Only 1 chick should be sellable");

        // Verify Item Listing
        List<SellableInventoryItemResponse> chickenItems = salesService.getSellableInventoryItems("CHICKEN", null, null, null, null, null, null);
        assertEquals(1, chickenItems.size());
        assertEquals("HEN-SELL-01", chickenItems.get(0).getCode());

        List<SellableInventoryItemResponse> roosterItems = salesService.getSellableInventoryItems("ROOSTER", null, null, null, null, null, null);
        assertEquals(1, roosterItems.size());
        assertEquals("ROOST-SELL-08", roosterItems.get(0).getCode());

        List<SellableInventoryItemResponse> chickItems = salesService.getSellableInventoryItems("CHICK", null, null, null, null, null, null);
        assertEquals(1, chickItems.size());
        assertEquals("CHK-SELL-09", chickItems.get(0).getCode());
    }

    @Test
    @DisplayName("Sellable Inventory: Eggs accurately exclude hatching, damaged, home use, and sold eggs")
    void testEggSellableAccuracy() {
        // Create an active sellable batch of 30 eggs (25 good, 5 damaged)
        EggBatch sellableBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-SELL-01")
                .batchDate(LocalDate.now())
                .totalEggs(30)
                .goodEggs(25)
                .damagedEggs(5)
                .status(EggBatchStatus.ACTIVE)
                .purpose(EggPurpose.SALE)
                .saleEligibility(SaleEligibility.AVAILABLE_FOR_SALE)
                .build());

        // Create a batch used for hatching (12 eggs, all kept for hatching)
        EggBatch hatchingBatch = eggBatchRepository.save(EggBatch.builder()
                .batchCode("EB-HATCH-02")
                .batchDate(LocalDate.now().minusDays(5))
                .totalEggs(12)
                .goodEggs(12)
                .damagedEggs(0)
                .selectedForHatching(12)
                .status(EggBatchStatus.INCUBATING)
                .purpose(EggPurpose.HATCHING)
                .saleEligibility(SaleEligibility.NOT_FOR_SALE)
                .build());

        incubatorBatchRepository.save(IncubatorBatch.builder()
                .batchCode("INC-01")
                .eggBatch(hatchingBatch)
                .startDate(LocalDate.now().minusDays(5))
                .expectedHatchDate(LocalDate.now().plusDays(16))
                .status(IncubatorStatus.ACTIVE)
                .eggsKeptForHatching(12)
                .build());

        // Available eggs should be exactly 25 (from sellableBatch)
        EggInventoryResponse inv = salesService.getEggInventory();
        assertEquals(25, inv.getAvailableEggs(), "Available eggs must only be genuine good sellable eggs");
        assertEquals(5, inv.getDamagedEggs(), "Damaged eggs must be counted correctly");

        // Attempting to sell 30 eggs should fail with exact message
        SalesOrderRequest excessiveOrder = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-EGG-FAIL")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .eggBatchId(sellableBatch.getId())
                                .quantity(30.0)
                                .unitPrice(10.0)
                                .build()
                ))
                .build();

        ValidationException ex = assertThrows(ValidationException.class, () -> salesService.createSalesOrder(excessiveOrder));
        assertTrue(ex.getMessage().contains("Only 25 undamaged eggs are currently available for sale."));

        // Selling 10 eggs should succeed and reduce available inventory to 15
        SalesOrderRequest validOrder = SalesOrderRequest.builder()
                .customerId(testCustomer.getId())
                .orderNumber("ORD-EGG-SUCCESS")
                .orderDate(LocalDate.now())
                .saleType(SaleType.EGG)
                .paymentMethod(PaymentMethod.CASH)
                .paymentStatus(PaymentStatus.PAID)
                .status(SalesOrderStatus.CONFIRMED)
                .items(List.of(
                        SalesOrderItemRequest.builder()
                                .itemType(ItemType.EGG_BATCH)
                                .eggBatchId(sellableBatch.getId())
                                .quantity(10.0)
                                .unitPrice(10.0)
                                .build()
                ))
                .build();

        salesService.createSalesOrder(validOrder);

        EggInventoryResponse invAfterSale = salesService.getEggInventory();
        assertEquals(15, invAfterSale.getAvailableEggs(), "Available eggs should be reduced by sold quantity");
        assertEquals(10, invAfterSale.getSoldEggs(), "Sold eggs should be 10");
    }
}
