package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.*;
import com.poultry.backend.service.HatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@Slf4j
@RestController
@RequestMapping({"/api/v1/hatching", "/hatching"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Natural Hatching Management", description = "Endpoints for traditional natural hatching lifecycle, chick recording, hen left nest, and completion tracking")
public class HatchingController {

    private final HatchingService hatchingService;

    @PostMapping("/start")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    @Operation(summary = "Start natural hatching", description = "Start a natural hatching cycle for a hen sitting on eggs.")
    public ResponseEntity<ApiResponse<IncubatorResponse>> startNaturalHatching(@Valid @RequestBody IncubatorRequest request) {
        log.info("REST request to start natural hatching for batch: {}", request.getBatchCode());
        IncubatorResponse response = hatchingService.createIncubator(request);
        return new ResponseEntity<>(ApiResponse.success(response, "Natural hatching started successfully"), HttpStatus.CREATED);
    }

    @GetMapping("/active")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get active natural hatching batches", description = "Retrieve all active natural hatching batches with calculated current day and chick counts.")
    public ResponseEntity<ApiResponse<List<IncubatorResponse>>> getActiveNaturalHatches() {
        log.info("REST request to get active natural hatches");
        List<IncubatorResponse> responses = hatchingService.getActiveNaturalHatches();
        return ResponseEntity.ok(ApiResponse.success(responses, "Active natural hatches retrieved successfully"));
    }

    @GetMapping("/history")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get natural hatching history", description = "Retrieve all completed and cancelled natural hatching batches.")
    public ResponseEntity<ApiResponse<List<IncubatorResponse>>> getHatchingHistory() {
        log.info("REST request to get natural hatching history");
        List<IncubatorResponse> responses = hatchingService.getHatchingHistory();
        return ResponseEntity.ok(ApiResponse.success(responses, "Natural hatching history retrieved successfully"));
    }

    @PostMapping("/{batchId}/record-chicks")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    @Operation(summary = "Record chicks born", description = "Record N chicks born for an active hatch batch using Module 1 Registration ID generator.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.ChickRegistrationSummaryResponse>> recordChicksBorn(
            @PathVariable Long batchId,
            @Valid @RequestBody NaturalHatchingDTOs.RecordChicksBornRequest request) {
        log.info("REST request to record {} chicks born for batch ID: {}", request != null ? request.getCount() : 0, batchId);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse summary = hatchingService.recordChicksBorn(batchId, request);
        return ResponseEntity.ok(ApiResponse.success(summary, "Chicks recorded successfully"));
    }

    @PostMapping({"/{batchId}/hen-left-nest", "/{batchId}/hen-left"})
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    @Operation(summary = "Mark hen left nest", description = "Record that the hen left the nest without terminating the active hatch lifecycle.")
    public ResponseEntity<ApiResponse<IncubatorResponse>> markHenLeft(
            @PathVariable Long batchId,
            @RequestBody(required = false) NaturalHatchingDTOs.MarkHenLeftRequest request,
            Principal principal) {
        String username = principal != null ? principal.getName() : "System";
        log.info("REST request by {} to mark hen left for batch ID: {}", username, batchId);
        IncubatorResponse response = hatchingService.markHenLeft(batchId, request, username);
        return ResponseEntity.ok(ApiResponse.success(response, "Hen left nest event recorded successfully"));
    }

    @PostMapping("/{batchId}/complete")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    @Operation(summary = "Complete hatching batch", description = "Mark natural hatching batch as completed.")
    public ResponseEntity<ApiResponse<IncubatorResponse>> completeHatching(
            @PathVariable Long batchId,
            @RequestBody(required = false) NaturalHatchingDTOs.CompleteHatchingRequest request,
            Principal principal) {
        String username = principal != null ? principal.getName() : "System";
        log.info("REST request by {} to complete hatching batch ID: {}", username, batchId);
        IncubatorResponse response = hatchingService.completeHatching(batchId, request, username);
        return ResponseEntity.ok(ApiResponse.success(response, "Hatching batch completed successfully"));
    }

    @GetMapping("/{batchId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get natural hatching batch details", description = "Retrieve natural hatching batch details by ID.")
    public ResponseEntity<ApiResponse<IncubatorResponse>> getHatchingBatchById(@PathVariable Long batchId) {
        log.info("REST request to get natural hatching batch ID: {}", batchId);
        IncubatorResponse response = hatchingService.getIncubatorById(batchId);
        return ResponseEntity.ok(ApiResponse.success(response, "Natural hatching batch details retrieved successfully"));
    }

    @GetMapping("/{batchId}/chicks")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get chicks for hatching batch", description = "Retrieve all chicks born from a specific natural hatching batch.")
    public ResponseEntity<ApiResponse<List<ChickenSummaryResponse>>> getChicksForBatch(@PathVariable Long batchId) {
        log.info("REST request to get chicks for hatching batch ID: {}", batchId);
        List<ChickenSummaryResponse> responses = hatchingService.getChicksForBatch(batchId);
        return ResponseEntity.ok(ApiResponse.success(responses, "Chicks retrieved successfully"));
    }

    @GetMapping("/eligible-hens")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get eligible mother hens for natural hatching", description = "Retrieves all active female hens with >= 8 eligible eggs and no active hatching batch.")
    public ResponseEntity<ApiResponse<List<NaturalHatchingDTOs.EligibleHenHatchingResponse>>> getEligibleHensForNaturalHatching() {
        log.info("REST request to get eligible mother hens for natural hatching");
        List<NaturalHatchingDTOs.EligibleHenHatchingResponse> responses = hatchingService.getEligibleHensForNaturalHatching();
        return ResponseEntity.ok(ApiResponse.success(responses, "Eligible hens for natural hatching retrieved successfully"));
    }

    @GetMapping("/eligible/{henId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get eligible natural hatching details for hen", description = "Calculates total, damaged, not damaged, eligible eggs, paired rooster, and active batch state for hen.")
    public ResponseEntity<ApiResponse<NaturalHatchingDTOs.EligibleHenHatchingResponse>> getEligibleHatchingInfoForHen(@PathVariable Long henId) {
        log.info("REST request to get eligible natural hatching info for hen ID: {}", henId);
        NaturalHatchingDTOs.EligibleHenHatchingResponse response = hatchingService.getEligibleHatchingInfoForHen(henId);
        return ResponseEntity.ok(ApiResponse.success(response, "Eligible natural hatching details retrieved successfully"));
    }

    @PostMapping("/start-natural")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    @Operation(summary = "Start natural hatching workflow", description = "Creates a natural hatching batch using authoritative egg count and worker-specified kept eggs.")
    public ResponseEntity<ApiResponse<IncubatorResponse>> startNaturalHatchingWorkflow(
            @Valid @RequestBody NaturalHatchingDTOs.StartNaturalHatchingRequest request) {
        log.info("REST request to start natural hatching for hen ID: {}, eggs kept: {}",
                request.getHenId(), request.getEggsKeptForHatching());
        IncubatorResponse response = hatchingService.startNaturalHatchingWorkflow(request);
        return new ResponseEntity<>(ApiResponse.success(response, "Natural hatching batch created successfully"), HttpStatus.CREATED);
    }
}
