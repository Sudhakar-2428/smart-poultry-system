package com.poultry.backend.service;

import com.poultry.backend.dto.LifecycleRulesDTOs;
import com.poultry.backend.entity.FarmLifecycleSetting;

public interface FarmLifecycleRulesService {

    FarmLifecycleSetting getEffectiveRules(Long farmId);

    LifecycleRulesDTOs.FarmLifecycleRulesResponse getRulesResponse(Long explicitFarmId);

    LifecycleRulesDTOs.FarmLifecycleRulesResponse updateRules(Long explicitFarmId, LifecycleRulesDTOs.UpdateFarmLifecycleRulesRequest request);

    int getEggIncubationDays(Long farmId);

    int getHatchingAutoCompletionDays(Long farmId);

    int getChickSeparationDays(Long farmId);

    int getGenderIdentificationDays(Long farmId);

    int getPairingToEggLayingDays(Long farmId);

    int getNaturalHatchingEggThreshold(Long farmId);

    int getBrooderDays(Long farmId);

    int getChickGrowthDays(Long farmId);

    int getAdultTransitionDays(Long farmId);

    int getMinimumPairingAgeDays(Long farmId);

    int getFeedStarterGrams(Long farmId);

    int getFeedGrowerGrams(Long farmId);

    int getFeedLayerGrams(Long farmId);

    int getFeedBreederGrams(Long farmId);

    int getFeedRoosterGrams(Long farmId);
}
