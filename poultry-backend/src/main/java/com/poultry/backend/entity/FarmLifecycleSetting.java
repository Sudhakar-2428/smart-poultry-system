package com.poultry.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "farm_lifecycle_settings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FarmLifecycleSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "farm_id", nullable = false, unique = true)
    private Long farmId;

    // 1. Egg Incubation Period (Default: 21 days)
    @Column(name = "egg_incubation_days", nullable = false)
    @Builder.Default
    private Integer eggIncubationDays = 21;

    // 2. Hatching Auto-Completion (Default: 25 days)
    @Column(name = "hatching_auto_completion_days", nullable = false)
    @Builder.Default
    private Integer hatchingAutoCompletionDays = 25;

    // 3. Chick Separation Eligibility (Default: 35 days)
    @Column(name = "chick_separation_days", nullable = false)
    @Builder.Default
    private Integer chickSeparationDays = 35;

    // 4. Gender Identification (Default: 35 days)
    @Column(name = "gender_identification_days", nullable = false)
    @Builder.Default
    private Integer genderIdentificationDays = 35;

    // 5. Pairing → Egg Laying (Default: 3 days)
    @Column(name = "pairing_to_egg_laying_days", nullable = false)
    @Builder.Default
    private Integer pairingToEggLayingDays = 3;

    // 6. Natural Hatching Egg Threshold (Default: 8 eggs)
    @Column(name = "natural_hatching_egg_threshold", nullable = false)
    @Builder.Default
    private Integer naturalHatchingEggThreshold = 8;

    // 7. Brooder Period (Default: 10 days)
    @Column(name = "brooder_days", nullable = false)
    @Builder.Default
    private Integer brooderDays = 10;

    // 8. Chick Growth Period (Default: 120 days)
    @Column(name = "chick_growth_days", nullable = false)
    @Builder.Default
    private Integer chickGrowthDays = 120;

    // 9. Adult Transition Age (Default: 120 days)
    @Column(name = "adult_transition_days", nullable = false)
    @Builder.Default
    private Integer adultTransitionDays = 120;

    // 10. Minimum Pairing Age (Default: 180 days)
    @Column(name = "minimum_pairing_age_days", nullable = false)
    @Builder.Default
    private Integer minimumPairingAgeDays = 180;

    // 11. Feed Standards (grams/day)
    @Column(name = "feed_starter_grams", nullable = false)
    @Builder.Default
    private Integer feedStarterGrams = 15;

    @Column(name = "feed_grower_grams", nullable = false)
    @Builder.Default
    private Integer feedGrowerGrams = 65;

    @Column(name = "feed_layer_grams", nullable = false)
    @Builder.Default
    private Integer feedLayerGrams = 120;

    @Column(name = "feed_breeder_grams", nullable = false)
    @Builder.Default
    private Integer feedBreederGrams = 140;

    @Column(name = "feed_rooster_grams", nullable = false)
    @Builder.Default
    private Integer feedRoosterGrams = 130;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 255)
    private String updatedBy;

    public static FarmLifecycleSetting createDefault(Long farmId) {
        return FarmLifecycleSetting.builder()
                .farmId(farmId)
                .eggIncubationDays(21)
                .hatchingAutoCompletionDays(25)
                .chickSeparationDays(35)
                .genderIdentificationDays(35)
                .pairingToEggLayingDays(3)
                .naturalHatchingEggThreshold(8)
                .brooderDays(10)
                .chickGrowthDays(120)
                .adultTransitionDays(120)
                .minimumPairingAgeDays(180)
                .feedStarterGrams(15)
                .feedGrowerGrams(65)
                .feedLayerGrams(120)
                .feedBreederGrams(140)
                .feedRoosterGrams(130)
                .updatedAt(LocalDateTime.now())
                .updatedBy("DEFAULT")
                .build();
    }
}
