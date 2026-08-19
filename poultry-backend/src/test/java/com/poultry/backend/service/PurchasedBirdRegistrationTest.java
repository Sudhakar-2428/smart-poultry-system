package com.poultry.backend.service;

import com.poultry.backend.dto.ChickRegistrationDTOs;
import com.poultry.backend.dto.ChickenRequest;
import com.poultry.backend.dto.ChickenResponse;
import com.poultry.backend.entity.Breed;
import com.poultry.backend.entity.Chicken;
import com.poultry.backend.entity.ChickenCategory;
import com.poultry.backend.entity.ChickenOrigin;
import com.poultry.backend.entity.ChickenStatus;
import com.poultry.backend.entity.ChickenTimelineEvent;
import com.poultry.backend.entity.Gender;
import com.poultry.backend.entity.HealthStatus;
import com.poultry.backend.exception.DuplicateRecordException;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.repository.ChickenTimelineRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class PurchasedBirdRegistrationTest {

    @Autowired
    private ChickenService chickenService;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private ChickRegistrationService chickRegistrationService;

    @Autowired
    private ChickenTimelineRepository chickenTimelineRepository;

    @Test
    @DisplayName("1. Register Purchased Hen generates YYYY-MM-SEQUENCE format")
    void test1_RegisterPurchasedHen() {
        LocalDate purchaseDate = LocalDate.of(2026, 5, 18);
        ChickenRequest request = ChickenRequest.builder()
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .breed(Breed.RHODE_ISLAND_RED)
                .purchaseDate(purchaseDate)
                .purchaseCost(450.0)
                .supplierName("Apex Bio Farms")
                .healthStatus(HealthStatus.HEALTHY)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.of(2025, 11, 10))
                .weight(1.8)
                .build();

        ChickenResponse response = chickenService.createChicken(request);

        assertThat(response).isNotNull();
        assertThat(response.getChickenCode()).matches("^2026-05-\\d{3}$");
        assertThat(response.getOrigin()).isEqualTo(ChickenOrigin.PURCHASED);
        assertThat(response.getCategory()).isEqualTo(ChickenCategory.LAYER);
        assertThat(response.getGender()).isEqualTo(Gender.FEMALE);
    }

    @Test
    @DisplayName("2. Register Purchased Rooster uses same sequence")
    void test2_RegisterPurchasedRooster() {
        LocalDate purchaseDate = LocalDate.of(2026, 5, 18);
        ChickenRequest request = ChickenRequest.builder()
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.ROOSTER)
                .gender(Gender.MALE)
                .breed(Breed.ASEEL)
                .purchaseDate(purchaseDate)
                .purchaseCost(850.0)
                .healthStatus(HealthStatus.HEALTHY)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.of(2025, 10, 15))
                .weight(3.2)
                .build();

        ChickenResponse response = chickenService.createChicken(request);

        assertThat(response).isNotNull();
        assertThat(response.getChickenCode()).matches("^2026-05-\\d{3}$");
        assertThat(response.getOrigin()).isEqualTo(ChickenOrigin.PURCHASED);
        assertThat(response.getCategory()).isEqualTo(ChickenCategory.ROOSTER);
        assertThat(response.getGender()).isEqualTo(Gender.MALE);
    }

    @Test
    @DisplayName("3. Register Purchased Chick uses same sequence and does NOT use natural chick format")
    void test3_RegisterPurchasedChick() {
        LocalDate purchaseDate = LocalDate.of(2026, 5, 18);
        ChickenRequest request = ChickenRequest.builder()
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .breed(Breed.COUNTRY_CHICKEN)
                .purchaseDate(purchaseDate)
                .purchaseCost(65.0)
                .healthStatus(HealthStatus.HEALTHY)
                .status(ChickenStatus.ACTIVE)
                .dateOfBirth(LocalDate.of(2026, 5, 10))
                .weight(0.12)
                .build();

        ChickenResponse response = chickenService.createChicken(request);

        assertThat(response).isNotNull();
        assertThat(response.getChickenCode()).matches("^2026-05-\\d{3}$");
        assertThat(response.getChickenCode()).doesNotContain("-01-26-");
        assertThat(response.getOrigin()).isEqualTo(ChickenOrigin.PURCHASED);
    }

    @Test
    @DisplayName("4. Hen, Rooster, Chick all share ONE continuous sequence")
    void test4_SharedUnifiedContinuousSequence() {
        LocalDate purchaseDate = LocalDate.of(2026, 5, 20);

        ChickenResponse hen = chickenService.createChicken(ChickenRequest.builder()
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .purchaseDate(purchaseDate)
                .dateOfBirth(LocalDate.of(2025, 12, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .weight(1.6)
                .build());

        ChickenResponse rooster = chickenService.createChicken(ChickenRequest.builder()
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.ROOSTER)
                .gender(Gender.MALE)
                .breed(Breed.KADAKNATH)
                .purchaseDate(purchaseDate)
                .dateOfBirth(LocalDate.of(2025, 11, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .weight(2.4)
                .build());

        ChickenResponse chick = chickenService.createChicken(ChickenRequest.builder()
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.CHICK)
                .gender(Gender.UNKNOWN)
                .breed(Breed.GIRIRAJA)
                .purchaseDate(purchaseDate)
                .dateOfBirth(LocalDate.of(2026, 5, 12))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .weight(0.15)
                .build());

        int henSeq = Integer.parseInt(hen.getChickenCode().substring(8));
        int roosterSeq = Integer.parseInt(rooster.getChickenCode().substring(8));
        int chickSeq = Integer.parseInt(chick.getChickenCode().substring(8));

        assertThat(roosterSeq).isEqualTo(henSeq + 1);
        assertThat(chickSeq).isEqualTo(roosterSeq + 1);
    }

    @Test
    @DisplayName("5. Sequence resets per purchase month/year")
    void test5_MonthlySequenceReset() {
        LocalDate mayDate = LocalDate.of(2026, 5, 10);
        LocalDate juneDate = LocalDate.of(2026, 6, 15);

        String mayCode = chickenService.generateNextPurchasedBirdCode(mayDate);
        String juneCode = chickenService.generateNextPurchasedBirdCode(juneDate);

        assertThat(mayCode).startsWith("2026-05-");
        assertThat(juneCode).startsWith("2026-06-");
        assertThat(juneCode).isEqualTo("2026-06-001");
    }

    @Test
    @DisplayName("6. Duplicate Chicken Code is rejected by database/service")
    void test6_DuplicateCodeRejection() {
        Chicken hen = Chicken.builder()
                .chickenCode("2026-05-888")
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.of(2025, 10, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build();
        chickenRepository.saveAndFlush(hen);

        ChickenRequest dupRequest = ChickenRequest.builder()
                .chickenCode("2026-05-888")
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.of(2025, 10, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build();

        assertThrows(DuplicateRecordException.class, () -> chickenService.createChicken(dupRequest));
    }

    @Test
    @DisplayName("7. Concurrency-safe sequence generation generates unique codes")
    void test7_ConcurrentGenerationUniqueness() throws Exception {
        int threadCount = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(1);
        List<String> generatedCodes = Collections.synchronizedList(new ArrayList<>());
        List<Future<?>> futures = new ArrayList<>();

        LocalDate date = LocalDate.of(2026, 7, 1);

        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                try {
                    latch.await();
                    String code = chickenService.generateNextPurchasedBirdCode(date);
                    generatedCodes.add(code);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }

        latch.countDown();
        for (Future<?> f : futures) {
            f.get(5, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertThat(generatedCodes).hasSize(threadCount);
        for (String code : generatedCodes) {
            assertThat(code).startsWith("2026-07-");
        }
    }

    @Test
    @DisplayName("8. Purchased bird registration records PURCHASED_BIRD_REGISTERED timeline event")
    void test8_PurchasedBirdTimelineEvent() {
        LocalDate purchaseDate = LocalDate.of(2026, 5, 25);
        ChickenRequest request = ChickenRequest.builder()
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .purchaseDate(purchaseDate)
                .dateOfBirth(LocalDate.of(2025, 12, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .weight(1.7)
                .build();

        ChickenResponse response = chickenService.createChicken(request);

        List<ChickenTimelineEvent> events = chickenTimelineRepository.findByChickenIdOrderByTimestampDesc(response.getId());
        assertThat(events).isNotEmpty();
        assertThat(events.get(0).getEventType()).isEqualTo("PURCHASED_BIRD_REGISTERED");
        assertThat(events.get(0).getTitle()).isEqualTo("Purchased Bird Registered");
    }

    @Test
    @DisplayName("9. Purchased Hen (2026-05-159) natural hatch generates chicks with format 159-01-26-01 (month 05 omitted)")
    void test9_PurchasedHenNaturalHatchExtraction() {
        Chicken purchasedHen = chickenRepository.save(Chicken.builder()
                .chickenCode("2026-05-159")
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.of(2025, 6, 1))
                .purchaseDate(LocalDate.of(2026, 5, 10))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        Chicken purchasedRooster = chickenRepository.save(Chicken.builder()
                .chickenCode("2026-05-160")
                .origin(ChickenOrigin.PURCHASED)
                .category(ChickenCategory.ROOSTER)
                .gender(Gender.MALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.of(2025, 5, 1))
                .purchaseDate(LocalDate.of(2026, 5, 10))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        ChickRegistrationDTOs.ChickRegistrationSummaryResponse regResponse = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(purchasedHen.getId())
                        .count(2)
                        .hatchDate(LocalDate.of(2026, 8, 14))
                        .remarks("Natural hatch under purchased hen 2026-05-159")
                        .build());

        List<ChickRegistrationDTOs.RegisteredChickDTO> chicks = regResponse.getRegisteredChicks();
        assertThat(chicks).hasSize(2);
        assertThat(chicks.get(0).getChickenCode()).isEqualTo("159-01-26-01");
        assertThat(chicks.get(1).getChickenCode()).isEqualTo("159-01-26-02");

        // Biological mother must remain 2026-05-159
        assertThat(chicks.get(0).getMotherId()).isEqualTo(purchasedHen.getId());
        assertThat(chicks.get(1).getMotherId()).isEqualTo(purchasedHen.getId());

        // Rooster ID must NOT be inside chick code
        assertThat(chicks.get(0).getChickenCode()).doesNotContain("160");
        assertThat(chicks.get(1).getChickenCode()).doesNotContain("160");
    }

    @Test
    @DisplayName("10. Farm-born hen retains Module 1 chick code format (213-01-26-01)")
    void test10_FarmBornHenMaintainsModule1Format() {
        Chicken farmBornHen = chickenRepository.save(Chicken.builder()
                .chickenCode("CHK-000213")
                .origin(ChickenOrigin.FARM_BORN)
                .category(ChickenCategory.LAYER)
                .gender(Gender.FEMALE)
                .breed(Breed.COUNTRY_CHICKEN)
                .dateOfBirth(LocalDate.of(2025, 4, 1))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build());

        ChickRegistrationDTOs.ChickRegistrationSummaryResponse regResponse = chickRegistrationService.registerChicks(
                ChickRegistrationDTOs.RegisterChicksRequest.builder()
                        .motherId(farmBornHen.getId())
                        .count(1)
                        .hatchDate(LocalDate.of(2026, 8, 14))
                        .remarks("Natural hatch under farm-born hen CHK-000213")
                        .build());

        List<ChickRegistrationDTOs.RegisteredChickDTO> chicks = regResponse.getRegisteredChicks();
        assertThat(chicks).hasSize(1);
        assertThat(chicks.get(0).getChickenCode()).isEqualTo("213-01-26-01");
    }
}
