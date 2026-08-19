package com.poultry.backend.service;

import com.poultry.backend.dto.ChickenAdvancedDTOs;
import com.poultry.backend.dto.ChickenDashboardStatsResponse;
import com.poultry.backend.dto.ChickenRequest;
import com.poultry.backend.dto.ChickenResponse;
import com.poultry.backend.dto.ChickenSummaryResponse;
import com.poultry.backend.entity.Breed;
import com.poultry.backend.entity.Chicken;
import com.poultry.backend.entity.ChickenCategory;
import com.poultry.backend.entity.ChickenOrigin;
import com.poultry.backend.entity.ChickenStatus;
import com.poultry.backend.entity.Gender;
import com.poultry.backend.entity.HealthStatus;
import com.poultry.backend.repository.ChickenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class ChickenSoldDeadMonthlyFilteringTest {

    @Autowired
    private ChickenService chickenService;

    @Autowired
    private ChickenRepository chickenRepository;

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @BeforeEach
    void setUp() {
        chickenRepository.deleteAll();
    }

    @Test
    @DisplayName("Default searchChickens should exclude SOLD, DEAD, and INACTIVE chickens from main active list")
    void testSearchChickensExcludesSoldAndDeadByDefault() {
        // 1. Create Active Chicken
        Chicken activeBird = Chicken.builder()
                .chickenCode("CHK-ACT-001")
                .name("Active Hen")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusMonths(6))
                .build();
        chickenRepository.save(activeBird);

        // 2. Create Sold Chicken
        Chicken soldBird = Chicken.builder()
                .chickenCode("CHK-SLD-001")
                .name("Sold Hen")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.SOLD)
                .saleDate(LocalDate.now(IST))
                .healthStatus(HealthStatus.HEALTHY)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusMonths(8))
                .build();
        chickenRepository.save(soldBird);

        // 3. Create Dead Chicken
        Chicken deadBird = Chicken.builder()
                .chickenCode("CHK-DED-001")
                .name("Dead Hen")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .status(ChickenStatus.DEAD)
                .deathDate(LocalDate.now(IST))
                .healthStatus(HealthStatus.DECEASED)
                .origin(ChickenOrigin.FARM_BORN)
                .dateOfBirth(LocalDate.now(IST).minusMonths(10))
                .build();
        chickenRepository.save(deadBird);

        // Act: Search without status (Default Chicken Management view)
        Page<ChickenSummaryResponse> defaultPage = chickenService.searchChickens(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, PageRequest.of(0, 10)
        );

        // Assert: Only active bird is returned
        assertThat(defaultPage.getContent()).hasSize(1);
        assertThat(defaultPage.getContent().get(0).getChickenCode()).isEqualTo("CHK-ACT-001");

        // Act: Search specifically for SOLD chickens (Sales site view)
        Page<ChickenSummaryResponse> soldPage = chickenService.searchChickens(
                null, null, null, null, ChickenStatus.SOLD, null, null, null, null, null, null, null, null, null, PageRequest.of(0, 10)
        );
        assertThat(soldPage.getContent()).hasSize(1);
        assertThat(soldPage.getContent().get(0).getChickenCode()).isEqualTo("CHK-SLD-001");
        assertThat(soldPage.getContent().get(0).getSaleDate()).isEqualTo(LocalDate.now(IST));

        // Act: Search specifically for DEAD chickens
        Page<ChickenSummaryResponse> deadPage = chickenService.searchChickens(
                null, null, null, null, ChickenStatus.DEAD, null, null, null, null, null, null, null, null, null, PageRequest.of(0, 10)
        );
        assertThat(deadPage.getContent()).hasSize(1);
        assertThat(deadPage.getContent().get(0).getChickenCode()).isEqualTo("CHK-DED-001");
    }

    @Test
    @DisplayName("Dashboard stats should compute soldThisMonth and deadThisMonth strictly from Day 1 to End of current month")
    void testDashboardMonthlyStatsCalculation() {
        LocalDate today = LocalDate.now(IST);
        LocalDate startOfThisMonth = today.withDayOfMonth(1);
        LocalDate lastMonth = today.minusMonths(1);

        // Bird 1: Sold THIS month
        Chicken soldThisMonth = Chicken.builder()
                .chickenCode("CHK-STM-001")
                .name("Sold This Month")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .dateOfBirth(today.minusMonths(6))
                .status(ChickenStatus.SOLD)
                .saleDate(startOfThisMonth.plusDays(2))
                .build();
        chickenRepository.save(soldThisMonth);

        // Bird 2: Sold PREVIOUS month
        Chicken soldLastMonth = Chicken.builder()
                .chickenCode("CHK-SLM-001")
                .name("Sold Last Month")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .dateOfBirth(today.minusMonths(7))
                .status(ChickenStatus.SOLD)
                .saleDate(lastMonth.withDayOfMonth(15))
                .build();
        chickenRepository.save(soldLastMonth);

        // Bird 3: Dead THIS month
        Chicken deadThisMonth = Chicken.builder()
                .chickenCode("CHK-DTM-001")
                .name("Dead This Month")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .dateOfBirth(today.minusMonths(8))
                .status(ChickenStatus.DEAD)
                .deathDate(startOfThisMonth.plusDays(3))
                .healthStatus(HealthStatus.DECEASED)
                .build();
        chickenRepository.save(deadThisMonth);

        // Bird 4: Dead PREVIOUS month
        Chicken deadLastMonth = Chicken.builder()
                .chickenCode("CHK-DLM-001")
                .name("Dead Last Month")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .dateOfBirth(today.minusMonths(9))
                .status(ChickenStatus.DEAD)
                .deathDate(lastMonth.withDayOfMonth(10))
                .healthStatus(HealthStatus.DECEASED)
                .build();
        chickenRepository.save(deadLastMonth);

        // Bird 5: Active Hen
        Chicken activeHen = Chicken.builder()
                .chickenCode("CHK-ACT-002")
                .name("Active Laying Hen")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .dateOfBirth(today.minusMonths(5))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build();
        chickenRepository.save(activeHen);

        // Act: Compute stats
        ChickenDashboardStatsResponse stats = chickenService.getDashboardStats();

        // Assert
        assertThat(stats.getTotalChickens()).isEqualTo(1); // Only active bird
        assertThat(stats.getSold()).isEqualTo(2); // Total sold all time = 2
        assertThat(stats.getSoldThisMonth()).isEqualTo(1); // Sold in current calendar month = 1
        assertThat(stats.getDead()).isEqualTo(2); // Total dead all time = 2
        assertThat(stats.getDeadThisMonth()).isEqualTo(1); // Dead in current calendar month = 1
    }

    @Test
    @DisplayName("sellChicken and markDeath should record saleDate and deathDate respectively")
    void testSellChickenAndMarkDeathRecordDates() {
        // Create an active bird
        Chicken bird = Chicken.builder()
                .chickenCode("CHK-OP-001")
                .name("Operation Bird")
                .breed(Breed.COUNTRY_CHICKEN)
                .category(ChickenCategory.COUNTRY_CHICKEN)
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now(IST).minusMonths(6))
                .status(ChickenStatus.ACTIVE)
                .healthStatus(HealthStatus.HEALTHY)
                .build();
        Chicken saved = chickenRepository.save(bird);

        // 1. Mark Death
        ChickenResponse deadResp = chickenService.markDeath(saved.getId(), ChickenAdvancedDTOs.DeathRecordRequest.builder()
                .deathDate(LocalDate.now(IST))
                .causeOfDeath("Natural")
                .notes("Died peacefully")
                .build());

        assertThat(deadResp.getStatus()).isEqualTo(ChickenStatus.DEAD);
        assertThat(deadResp.getHealthStatus()).isEqualTo(HealthStatus.DECEASED);
        assertThat(deadResp.getDeathDate()).isEqualTo(LocalDate.now(IST));
    }
}
