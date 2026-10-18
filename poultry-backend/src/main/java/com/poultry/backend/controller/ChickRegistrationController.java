package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.ChickRegistrationDTOs;
import com.poultry.backend.service.ChickRegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping({"/api/v1/chick-registration", "/chick-registration"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Automatic Chick Registration", description = "Endpoints for automatic registration of farm-born chicks, intelligent code generation, parent stats, and reports")
public class ChickRegistrationController {

    private final ChickRegistrationService chickRegistrationService;

    @PostMapping("/register")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Register newly born chicks", description = "Register N newly born chicks with permanent registration IDs (MOTHER-BATCH-YEAR-CHICK).")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.ChickRegistrationSummaryResponse>> registerChicks(@RequestBody ChickRegistrationDTOs.RegisterChicksRequest request) {
        log.info("REST request to register chicks for mother hen ID: {}", request != null ? request.getMotherId() : null);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse response = chickRegistrationService.registerChicks(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Chick registration processed successfully"));
    }

    @PostMapping("/hatch-batch/{incubatorBatchId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Process automatic chick registration", description = "Automatically create chick records and intelligent IDs for all healthy chicks in a hatch batch.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.ChickRegistrationSummaryResponse>> registerChicksForHatchBatch(@PathVariable Long incubatorBatchId) {
        log.info("REST request to process automatic chick registration for hatch batch ID: {}", incubatorBatchId);
        ChickRegistrationDTOs.ChickRegistrationSummaryResponse response = chickRegistrationService.registerChicksForHatchBatch(incubatorBatchId);
        return ResponseEntity.ok(ApiResponse.success(response, "Chick registration processed successfully"));
    }

    @GetMapping("/parents/{chickenId}/stats")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get parent production statistics", description = "Retrieve total hatch batches, total chicks produced, and partner hens for a parent hen/rooster.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.ParentChickStatsResponse>> getParentChickStats(@PathVariable Long chickenId) {
        log.info("REST request to fetch parent production stats for chicken ID: {}", chickenId);
        ChickRegistrationDTOs.ParentChickStatsResponse response = chickRegistrationService.getParentChickStats(chickenId);
        return ResponseEntity.ok(ApiResponse.success(response, "Parent statistics retrieved successfully"));
    }

    @GetMapping("/reports")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get chick registration reports", description = "Retrieve chick reports grouped by mother, father, hatch batch, or overall date.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.ChickReportDTO>> getChickReport(
            @RequestParam(defaultValue = "ALL") String reportType,
            @RequestParam(required = false) Long filterId) {

        log.info("REST request to fetch chick report. Type: {}, FilterID: {}", reportType, filterId);
        ChickRegistrationDTOs.ChickReportDTO report = chickRegistrationService.getChickReport(reportType, filterId);
        return ResponseEntity.ok(ApiResponse.success(report, "Chick report generated successfully"));
    }

    @GetMapping("/mother/{motherId}/chicks")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get chicks currently under mother hen", description = "Retrieve all chicks currently with a mother hen, calculated age, and Day 35 separation eligibility.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.ChickWithHenSummaryDTO>> getChicksWithHenForMother(@PathVariable Long motherId) {
        log.info("REST request to fetch chicks with hen for mother ID: {}", motherId);
        ChickRegistrationDTOs.ChickWithHenSummaryDTO summary = chickRegistrationService.getChicksWithHenForMother(motherId);
        return ResponseEntity.ok(ApiResponse.success(summary, "Chicks with hen retrieved successfully"));
    }

    @PostMapping("/separate")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Separate selected chicks from mother", description = "Separate selected chicks from mother hen on or after Day 35, integrating them into main flock count.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.SeparateChicksResponse>> separateChicks(
            @RequestBody ChickRegistrationDTOs.SeparateChicksRequest request,
            java.security.Principal principal) {
        String username = principal != null ? principal.getName() : "System";
        log.info("REST request by {} to separate chicks from mother ID: {}", username, request != null ? request.getMotherId() : null);
        ChickRegistrationDTOs.SeparateChicksResponse response = chickRegistrationService.separateChicks(request, username);
        return ResponseEntity.ok(ApiResponse.success(response, "Chicks separated successfully"));
    }

    @GetMapping("/chicks-with-hen/stats")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get overall Chicks With Hen stats", description = "Retrieve total count of unseparated chicks currently with mothers across the farm.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.ChickWithHenSummaryDTO>> getOverallChicksWithHenStats() {
        log.info("REST request to fetch overall Chicks With Hen stats");
        ChickRegistrationDTOs.ChickWithHenSummaryDTO stats = chickRegistrationService.getOverallChicksWithHenStats();
        return ResponseEntity.ok(ApiResponse.success(stats, "Chicks with hen stats retrieved successfully"));
    }

    @PostMapping("/gender")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Identify or update chick gender", description = "Explicitly assign MALE or FEMALE gender to a chick, or mark as PENDING.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.IdentifyChickGenderResponse>> identifyGender(
            @RequestBody ChickRegistrationDTOs.IdentifyChickGenderRequest request,
            java.security.Principal principal) {
        String username = principal != null ? principal.getName() : "System";
        log.info("REST request by {} to identify gender for chick ID: {}", username, request != null ? request.getChickId() : null);
        ChickRegistrationDTOs.IdentifyChickGenderResponse response = chickRegistrationService.identifyGender(request, username);
        return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
    }

    @GetMapping("/gender/pending")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get chicks pending gender identification", description = "Retrieve list of all chicks whose gender is pending identification.")
    public ResponseEntity<ApiResponse<java.util.List<ChickRegistrationDTOs.RegisteredChickDTO>>> getPendingGenderChicks() {
        log.info("REST request to fetch chicks pending gender identification");
        java.util.List<ChickRegistrationDTOs.RegisteredChickDTO> list = chickRegistrationService.getPendingGenderChicks();
        return ResponseEntity.ok(ApiResponse.success(list, "Pending gender chicks retrieved successfully"));
    }

    @PostMapping("/transfer")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Transfer separated chick to another foster hen", description = "Transfer a separated chick or batch of separated chicks to an eligible adult foster hen.")
    public ResponseEntity<ApiResponse<ChickRegistrationDTOs.TransferChickResponse>> transferChicks(
            @RequestBody ChickRegistrationDTOs.TransferChickRequest request,
            java.security.Principal principal) {
        String username = principal != null ? principal.getName() : "System";
        log.info("REST request by {} to transfer chicks to destination hen ID: {}", username, request != null ? request.getDestinationHenId() : null);
        ChickRegistrationDTOs.TransferChickResponse response = chickRegistrationService.transferChicks(request, username);
        return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
    }
}
