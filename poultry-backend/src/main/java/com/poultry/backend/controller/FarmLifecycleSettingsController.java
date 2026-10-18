package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.LifecycleRulesDTOs;
import com.poultry.backend.service.FarmLifecycleRulesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping({
        "/api/v1/farm/lifecycle-rules",
        "/api/v1/settings/lifecycle-rules",
        "/farm/lifecycle-rules",
        "/settings/lifecycle-rules",
        "/api/v1/farms/{farmId}/lifecycle-settings",
        "/farms/{farmId}/lifecycle-settings",
        "/api/v1/farms/{farmId}/lifecycle-rules",
        "/farms/{farmId}/lifecycle-rules"
})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Farm Lifecycle Rules", description = "Endpoints for viewing and configuring farm-specific poultry lifecycle rules")
public class FarmLifecycleSettingsController {

    private final FarmLifecycleRulesService lifecycleRulesService;

    @GetMapping
    @Operation(summary = "Get current farm lifecycle rules", description = "Retrieves the authoritative 10 lifecycle settings for the active farm")
    public ResponseEntity<ApiResponse<LifecycleRulesDTOs.FarmLifecycleRulesResponse>> getLifecycleRules(
            @PathVariable(required = false) Long farmId,
            @RequestParam(required = false) Long farmIdParam
    ) {
        Long targetFarmId = farmId != null ? farmId : farmIdParam;
        log.info("REST request to get lifecycle rules for farm ID: {}", targetFarmId);
        LifecycleRulesDTOs.FarmLifecycleRulesResponse response = lifecycleRulesService.getRulesResponse(targetFarmId);
        return ResponseEntity.ok(ApiResponse.success(response, "Farm lifecycle rules retrieved successfully"));
    }

    @PutMapping
    @Operation(summary = "Update farm lifecycle rules", description = "Allows Primary Owner or authorized Farm Manager to modify the 10 lifecycle settings.")
    public ResponseEntity<ApiResponse<LifecycleRulesDTOs.FarmLifecycleRulesResponse>> updateLifecycleRules(
            @PathVariable(required = false) Long farmId,
            @RequestParam(required = false) Long farmIdParam,
            @Valid @RequestBody LifecycleRulesDTOs.UpdateFarmLifecycleRulesRequest request
    ) {
        Long targetFarmId = farmId != null ? farmId : farmIdParam;
        log.info("REST request to update lifecycle rules for farm ID: {}", targetFarmId);
        LifecycleRulesDTOs.FarmLifecycleRulesResponse response = lifecycleRulesService.updateRules(targetFarmId, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Lifecycle rules updated successfully."));
    }
}
