package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.MasterDataDTOs.CreateMasterDataRequest;
import com.poultry.backend.dto.MasterDataDTOs.MasterDataResponse;
import com.poultry.backend.dto.MasterDataDTOs.UpdateMasterDataRequest;
import com.poultry.backend.entity.MasterDataCategory;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.FarmMasterDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping({"/api/v1/farms/{farmId}/master-data", "/farms/{farmId}/master-data"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Farm Master Data", description = "Centralized, farm-specific Master-Data configuration endpoints")
public class FarmMasterDataController {

    private final FarmMasterDataService masterDataService;
    private final com.poultry.backend.service.WorkerPermissionService permissionService;

    @GetMapping("/permissions/me")
    @Operation(summary = "Get current user configuration permissions on this farm")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> getMyPermissions(
            @PathVariable Long farmId,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        java.util.Map<String, Object> perms = permissionService.getMyConfigurationPermissions(farmId, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(perms, "Configuration permissions retrieved successfully"));
    }

    @GetMapping
    @Operation(summary = "List master data items", description = "Get farm master data, optionally filtered by category and active status")
    public ResponseEntity<ApiResponse<List<MasterDataResponse>>> getMasterData(
            @PathVariable Long farmId,
            @RequestParam(required = false) MasterDataCategory category,
            @RequestParam(required = false, defaultValue = "false") Boolean activeOnly
    ) {
        List<MasterDataResponse> list;
        if (category != null) {
            list = masterDataService.getMasterDataByCategory(farmId, category, activeOnly);
        } else {
            list = masterDataService.getAllMasterData(farmId, activeOnly);
        }
        return ResponseEntity.ok(ApiResponse.success(list, "Master data retrieved successfully"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get master data item by ID")
    public ResponseEntity<ApiResponse<MasterDataResponse>> getMasterDataById(
            @PathVariable Long farmId,
            @PathVariable Long id
    ) {
        MasterDataResponse response = masterDataService.getMasterDataById(farmId, id);
        return ResponseEntity.ok(ApiResponse.success(response, "Master data item retrieved successfully"));
    }

    @PostMapping
    @Operation(summary = "Create master data item", description = "Add a new breed, feed type, payment method, category, etc.")
    public ResponseEntity<ApiResponse<MasterDataResponse>> createMasterData(
            @PathVariable Long farmId,
            @Valid @RequestBody CreateMasterDataRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        log.info("Creating master data item in farm {} by {}: category={}, name={}",
                farmId, userDetails != null ? userDetails.getUsername() : "anon", request.getCategory(), request.getName());
        MasterDataResponse response = masterDataService.createMasterData(farmId, request, userDetails);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Master data created successfully"));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update master data item", description = "Update details of an existing master data entry")
    public ResponseEntity<ApiResponse<MasterDataResponse>> updateMasterData(
            @PathVariable Long farmId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateMasterDataRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        log.info("Updating master data item {} in farm {} by {}: name={}",
                id, farmId, userDetails != null ? userDetails.getUsername() : "anon", request.getName());
        MasterDataResponse response = masterDataService.updateMasterData(farmId, id, request, userDetails);
        return ResponseEntity.ok(ApiResponse.success(response, "Master data updated successfully"));
    }

    @PatchMapping("/{id}/toggle-status")
    @Operation(summary = "Toggle active/inactive status", description = "Enable or disable visibility in dropdowns (soft deactivation)")
    public ResponseEntity<ApiResponse<MasterDataResponse>> toggleStatus(
            @PathVariable Long farmId,
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        log.info("Toggling master data item {} status in farm {} by {}",
                id, farmId, userDetails != null ? userDetails.getUsername() : "anon");
        MasterDataResponse response = masterDataService.toggleMasterDataStatus(farmId, id, userDetails);
        return ResponseEntity.ok(ApiResponse.success(response, "Master data status updated successfully"));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Deactivate/delete master data item", description = "Soft deactivates system or referenced items; removes unreferenced custom entries")
    public ResponseEntity<ApiResponse<MasterDataResponse>> deleteMasterData(
            @PathVariable Long farmId,
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        log.info("Deleting/deactivating master data item {} in farm {} by {}",
                id, farmId, userDetails != null ? userDetails.getUsername() : "anon");
        MasterDataResponse response = masterDataService.deleteMasterData(farmId, id, userDetails);
        return ResponseEntity.ok(ApiResponse.success(response, "Master data entry removed successfully"));
    }
}
