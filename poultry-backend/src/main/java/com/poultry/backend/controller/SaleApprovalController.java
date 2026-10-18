package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.SaleApprovalDTOs.*;
import com.poultry.backend.entity.SaleApprovalStatus;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.SaleApprovalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping({"/api/v1/sales/approval-requests", "/api/v1/sales-orders/approval-requests"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Sales Approval Requests", description = "Endpoints for managing protected inventory sales approvals, department reviews, and reservations")
public class SaleApprovalController {

    private final SaleApprovalService approvalService;

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Submit a sales approval request", description = "Create approval request for protected chickens, roosters, chicks, or eggs")
    public ResponseEntity<ApiResponse<SaleApprovalResponse>> createApprovalRequest(
            @Valid @RequestBody SaleApprovalCreateRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to submit sales approval request by user: {}", userDetails.getUsername());
        SaleApprovalResponse response = approvalService.createApprovalRequest(request, userDetails.getUsername());
        return new ResponseEntity<>(ApiResponse.success(response, "Sales approval request created successfully"), HttpStatus.CREATED);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get list of sales approval requests", description = "Retrieve approval requests filtered by farm and optional status (PENDING, APPROVED, REJECTED)")
    public ResponseEntity<ApiResponse<List<SaleApprovalResponse>>> getApprovalRequests(
            @RequestParam(required = false) Long farmId,
            @RequestParam(required = false) SaleApprovalStatus status,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to list sales approval requests for user: {}, status: {}", userDetails.getUsername(), status);
        List<SaleApprovalResponse> response = approvalService.getApprovalRequests(farmId, status, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "Approval requests retrieved successfully"));
    }

    @GetMapping("/counts")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get counts of approval requests by status", description = "Returns total count of PENDING, APPROVED, REJECTED, and ALL requests for current farm")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getApprovalCounts(
            @RequestParam(required = false) Long farmId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request for approval request counts by user: {}", userDetails.getUsername());
        Map<String, Long> counts = approvalService.getApprovalCounts(farmId, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(counts, "Approval counts retrieved successfully"));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get approval request by ID", description = "Retrieve complete detail for an approval request including source inventory items")
    public ResponseEntity<ApiResponse<SaleApprovalResponse>> getApprovalRequestById(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to get sales approval request ID: {} by user: {}", id, userDetails.getUsername());
        SaleApprovalResponse response = approvalService.getApprovalRequestById(id, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "Approval request details retrieved successfully"));
    }

    @GetMapping("/code/{code}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get approval request by code", description = "Retrieve complete detail for an approval request by human-readable code e.g. SAR-2026-00001")
    public ResponseEntity<ApiResponse<SaleApprovalResponse>> getApprovalRequestByCode(
            @PathVariable String code,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to get sales approval request Code: {} by user: {}", code, userDetails.getUsername());
        SaleApprovalResponse response = approvalService.getApprovalRequestByCode(code, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "Approval request details retrieved successfully"));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Approve sales request and reserve inventory", description = "Responsible department worker/manager approves request and reserves inventory for this sale")
    public ResponseEntity<ApiResponse<SaleApprovalResponse>> approveRequest(
            @PathVariable Long id,
            @RequestBody(required = false) SaleApprovalDecisionRequest decision,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to approve sales request ID: {} by user: {}", id, userDetails.getUsername());
        SaleApprovalResponse response = approvalService.approveRequest(id, decision, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "Sales approval request approved and inventory reserved"));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Reject sales request with reason", description = "Rejects request; inventory remains protected and not for sale")
    public ResponseEntity<ApiResponse<SaleApprovalResponse>> rejectRequest(
            @PathVariable Long id,
            @Valid @RequestBody SaleApprovalDecisionRequest decision,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to reject sales request ID: {} by user: {}", id, userDetails.getUsername());
        SaleApprovalResponse response = approvalService.rejectRequest(id, decision, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "Sales approval request rejected"));
    }
}
