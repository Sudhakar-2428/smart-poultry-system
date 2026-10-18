package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.*;
import com.poultry.backend.entity.PaymentStatus;
import com.poultry.backend.entity.SaleType;
import com.poultry.backend.entity.SalesOrderStatus;
import com.poultry.backend.service.SalesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.poultry.backend.service.InventoryAllocationService;
import com.poultry.backend.dto.SalesAllocationDTOs.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@Slf4j
@RestController
@RequestMapping({"/api/v1/sales-orders", "/sales-orders"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Sales Order Management", description = "Endpoints for managing sales, invoices, items, and billing checkout workflows")
public class SalesOrderController {
    private final com.poultry.backend.service.SalesService salesService;
    private final com.poultry.backend.service.InventoryAllocationService allocationService;
    private final com.poultry.backend.security.FarmSecurityContext farmSecurityContext;

    @PostMapping
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Log a new sales order invoice", description = "Creates a sales invoice. Validates inventory locks.")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> createSalesOrder(
            @Valid @RequestBody SalesOrderRequest request,
            @RequestHeader(value = "X-Farm-Id", required = false) String xFarmId) {
        log.info("REST request to capture sales order. Number: {}", request.getOrderNumber());
        if (request.getFarmId() == null) {
            request.setFarmId(farmSecurityContext.resolveAuthorizedFarmId(com.poultry.backend.security.FarmSecurityContext.parseFarmId(xFarmId)));
        }
        SalesOrderResponse response = salesService.createSalesOrder(request);
        return new ResponseEntity<>(ApiResponse.success(response, "Sales order captured successfully"), HttpStatus.CREATED);
    }

    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Get sales order invoice by ID", description = "Retrieves full invoice details, prices, tax details, and order items.")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> getSalesOrderById(@PathVariable Long id) {
        log.info("REST request to view sales order ID: {}", id);
        SalesOrderResponse response = salesService.getSalesOrderById(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Sales order retrieved successfully"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Modify sales order details", description = "Edit draft/confirmed sales invoices. Restored/re-locked inventories.")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> updateSalesOrder(
            @PathVariable Long id,
            @Valid @RequestBody SalesOrderRequest request) {
        log.info("REST request to update sales order ID: {}", id);
        SalesOrderResponse response = salesService.updateSalesOrder(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Sales order updated successfully"));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Transition sales order status", description = "Progress status between DRAFT, CONFIRMED, COMPLETED, or CANCELLED.")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> updateOrderStatus(
            @PathVariable Long id,
            @Valid @RequestBody SalesOrderStatusRequest request) {
        log.info("REST request to patch sales order status ID: {} to {}", id, request.getStatus());
        SalesOrderResponse response = salesService.updateOrderStatus(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Sales order status updated successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Search sales orders catalog", description = "Query orders by buyers, status, payment state, birds/egg items reference with pagination.")
    public ResponseEntity<ApiResponse<Page<SalesOrderSummaryResponse>>> searchSalesOrders(
            @RequestParam(required = false) Long farmId,
            @RequestHeader(value = "X-Farm-Id", required = false) String xFarmId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) SaleType saleType,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) SalesOrderStatus orderStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate orderDate,
            @RequestParam(required = false) Long chickenId,
            @RequestParam(required = false) Long eggBatchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id,desc") String sort) {

        Long parsedHeaderFarmId = com.poultry.backend.security.FarmSecurityContext.parseFarmId(xFarmId);
        log.info("REST request to search sales orders. farmId: {}, xFarmId: {}", farmId, xFarmId);
        Long resolvedFarmId = farmSecurityContext.resolveAuthorizedFarmId(farmId != null ? farmId : parsedHeaderFarmId);

        String[] sortParts = sort.split(",");
        Sort sortOrder = sortParts.length > 1 && sortParts[1].equalsIgnoreCase("asc")
                ? Sort.by(sortParts[0]).ascending()
                : Sort.by(sortParts[0]).descending();

        Pageable pageable = PageRequest.of(page, size, sortOrder);
        Page<SalesOrderSummaryResponse> results = salesService.searchSalesOrders(
                resolvedFarmId, customerId, saleType, paymentStatus, orderStatus, orderDate, chickenId, eggBatchId, startDate, endDate, pageable
        );

        return ResponseEntity.ok(ApiResponse.success(results, "Sales orders search completed successfully"));
    }

    @GetMapping("/egg-inventory")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Get aggregate sellable egg inventory", description = "Retrieve total collected, damaged, sold, and available sellable egg counts.")
    public ResponseEntity<ApiResponse<EggInventoryResponse>> getEggInventory() {
        log.info("REST request to fetch sellable egg inventory");
        EggInventoryResponse response = salesService.getEggInventory();
        return ResponseEntity.ok(ApiResponse.success(response, "Egg inventory retrieved successfully"));
    }

    @PostMapping("/allocate")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Allocate inventory for sale", description = "Smart allocation of inventory based on requirements.")
    public ResponseEntity<ApiResponse<AllocationResult>> allocateInventory(@Valid @RequestBody AllocationRequest request) {
        log.info("REST request to allocate inventory: {} of type {}", request.getQuantity(), request.getProductType());
        String prodType = request.getProductType() != null ? request.getProductType().trim().toUpperCase() : "";
        AllocationResult result;
        if ("EGG".equals(prodType) || "EGGS".equals(prodType)) {
            result = allocationService.allocateEggs(request);
        } else if ("CHICKEN".equals(prodType) || "CHICKENS".equals(prodType)) {
            result = allocationService.allocateChickens(request);
        } else if ("ROOSTER".equals(prodType) || "ROOSTERS".equals(prodType)) {
            result = allocationService.allocateRoosters(request);
        } else if ("CHICK".equals(prodType) || "CHICKS".equals(prodType)) {
            result = allocationService.allocateChicks(request);
        } else {
            throw new IllegalArgumentException("Unknown product type: " + request.getProductType());
        }
        return ResponseEntity.ok(ApiResponse.success(result, "Inventory allocation generated successfully"));
    }

    @GetMapping("/sellable-inventory")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Get sellable inventory summary", description = "Retrieves counts of available chickens, roosters, chicks, and eggs.")
    public ResponseEntity<ApiResponse<java.util.Map<String, Long>>> getSellableInventory() {
        log.info("REST request to fetch sellable inventory summary");
        java.util.Map<String, Long> summary = salesService.getSellableInventorySummary();
        return ResponseEntity.ok(ApiResponse.success(summary, "Sellable inventory retrieved successfully"));
    }

    @GetMapping("/sellable-inventory/items")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Get sellable inventory item-level catalog", description = "Retrieves sellable inventory items filtered by category, eligibility, breed, gender, and weight.")
    public ResponseEntity<ApiResponse<java.util.List<SellableInventoryItemResponse>>> getSellableInventoryItems(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String eligibility,
            @RequestParam(required = false) String breed,
            @RequestParam(required = false) String gender,
            @RequestParam(required = false) Double minWeight,
            @RequestParam(required = false) Double maxWeight,
            @RequestParam(required = false) String query) {
        log.info("REST request to fetch sellable inventory items for category: {}, eligibility: {}", category, eligibility);
        java.util.List<SellableInventoryItemResponse> items = salesService.getSellableInventoryItems(
                category, eligibility, breed, gender, minWeight, maxWeight, query
        );
        return ResponseEntity.ok(ApiResponse.success(items, "Sellable inventory items retrieved successfully"));
    }

    @GetMapping("/analytics")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Get sales dashboard analytics & KPI overview", description = "Retrieves sales KPIs and chart metrics for specified period (today, week, month)")
    public ResponseEntity<ApiResponse<SalesAnalyticsResponse>> getSalesAnalytics(
            @RequestParam(defaultValue = "week") String period) {
        log.info("REST request to fetch sales analytics for period: {}", period);
        SalesAnalyticsResponse analytics = salesService.getSalesAnalytics(period);
        return ResponseEntity.ok(ApiResponse.success(analytics, "Sales analytics retrieved successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Delete sales order", description = "Deletes a sales order by ID.")
    public ResponseEntity<ApiResponse<Void>> deleteSalesOrder(@PathVariable Long id) {
        log.info("REST request to delete sales order ID: {}", id);
        salesService.deleteSalesOrder(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Sales order deleted successfully"));
    }
}
