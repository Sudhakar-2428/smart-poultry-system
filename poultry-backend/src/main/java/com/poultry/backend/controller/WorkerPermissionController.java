package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.MasterDataDTOs.UpdateWorkerPermissionRequest;
import com.poultry.backend.dto.MasterDataDTOs.WorkerPermissionResponse;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.WorkerPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping({"/api/v1/farms/{farmId}/workers/{workerId}/permissions", "/farms/{farmId}/workers/{workerId}/permissions"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Worker Permissions", description = "Endpoints for managing farm manager elevated configuration permissions")
public class WorkerPermissionController {

    private final WorkerPermissionService permissionService;

    @GetMapping
    @Operation(summary = "Get worker configuration permissions", description = "Retrieve Master-Data and Lifecycle settings permissions for a manager")
    public ResponseEntity<ApiResponse<WorkerPermissionResponse>> getPermissions(
            @PathVariable Long farmId,
            @PathVariable Long workerId,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        log.info("Fetching permissions for worker {} in farm {} by {}", workerId, farmId, userDetails.getUsername());
        WorkerPermissionResponse response = permissionService.getWorkerPermissions(farmId, workerId, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "Worker permissions retrieved successfully"));
    }

    @PutMapping
    @Operation(summary = "Update worker configuration permissions", description = "Grant or revoke Master-Data and Lifecycle settings permissions (Primary Owner only)")
    public ResponseEntity<ApiResponse<WorkerPermissionResponse>> updatePermissions(
            @PathVariable Long farmId,
            @PathVariable Long workerId,
            @Valid @RequestBody UpdateWorkerPermissionRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        log.info("Updating permissions for worker {} in farm {} by {}", workerId, farmId, userDetails.getUsername());
        WorkerPermissionResponse response = permissionService.updateWorkerPermissions(farmId, workerId, request, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "Worker permissions updated successfully"));
    }
}
