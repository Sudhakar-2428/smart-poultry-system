package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.CustomerRequest;
import com.poultry.backend.dto.CustomerResponse;
import com.poultry.backend.entity.CustomerStatus;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.SalesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping({"/api/v1/customers", "/customers"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Customer Management", description = "Endpoints for managing client/buyer/distributor CRM profiles")
public class CustomerController {

    private final SalesService salesService;

    @PostMapping
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SALES_MANAGER', 'MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Create customer profile", description = "Registers a new customer client.")
    public ResponseEntity<ApiResponse<CustomerResponse>> createCustomer(
            @Valid @RequestBody CustomerRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        log.info("REST request to create customer. Name: {}, User: {}", request.getCustomerName(), userDetails != null ? userDetails.getUsername() : "anonymous");
        String callerEmail = userDetails != null ? userDetails.getUsername() : null;
        CustomerResponse response = salesService.createCustomer(request, callerEmail);
        return new ResponseEntity<>(ApiResponse.success(response, "Customer created successfully"), HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SALES_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Get customer by ID", description = "Retrieve specific customer directory details.")
    public ResponseEntity<ApiResponse<CustomerResponse>> getCustomerById(@PathVariable Long id) {
        log.info("REST request to view customer ID: {}", id);
        CustomerResponse response = salesService.getCustomerById(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Customer retrieved successfully"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SALES_MANAGER', 'MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Update customer details", description = "Allows modifying code, address status, types, and contacts.")
    public ResponseEntity<ApiResponse<CustomerResponse>> updateCustomer(
            @PathVariable Long id,
            @Valid @RequestBody CustomerRequest request) {
        log.info("REST request to update customer ID: {}", id);
        CustomerResponse response = salesService.updateCustomer(id, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Customer updated successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SALES_MANAGER', 'MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Delete customer profiles", description = "Removes a customer CRM entry from directory.")
    public ResponseEntity<ApiResponse<Void>> deleteCustomer(@PathVariable Long id) {
        log.info("REST request to delete customer ID: {}", id);
        salesService.deleteCustomer(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Customer deleted successfully"));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SALES_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Search customers catalog", description = "Find clients under specific statuses with sorting, partial search, and pagination.")
    public ResponseEntity<ApiResponse<Page<CustomerResponse>>> searchCustomers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CustomerStatus status,
            @RequestParam(required = false) Long farmId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id,desc") String sort,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        log.info("REST request to search customers. Query: '{}', status: {}, farmId: {}", q, status, farmId);

        String[] sortParts = sort.split(",");
        Sort sortOrder = sortParts.length > 1 && sortParts[1].equalsIgnoreCase("asc")
                ? Sort.by(sortParts[0]).ascending()
                : Sort.by(sortParts[0]).descending();

        Pageable pageable = PageRequest.of(page, size, sortOrder);
        Page<CustomerResponse> results = salesService.searchCustomers(q, status, farmId, pageable);

        return ResponseEntity.ok(ApiResponse.success(results, "Customers search completed successfully"));
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('PRIMARY_OWNER', 'CO_OWNER', 'FARM_MANAGER', 'SALES_MANAGER', 'WORKER', 'SUPER_ADMIN', 'ADMIN', 'MANAGER', 'USER')")
    @Operation(summary = "Contact-app style customer search", description = "Instant search by partial name, partial phone digits, code, or area.")
    public ResponseEntity<ApiResponse<Page<CustomerResponse>>> searchCustomersInstant(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CustomerStatus status,
            @RequestParam(required = false) Long farmId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "customerName,asc") String sort,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        log.info("REST request for instant customer search. Query: '{}', farmId: {}", q, farmId);

        String[] sortParts = sort.split(",");
        Sort sortOrder = sortParts.length > 1 && sortParts[1].equalsIgnoreCase("desc")
                ? Sort.by(sortParts[0]).descending()
                : Sort.by(sortParts[0]).ascending();

        Pageable pageable = PageRequest.of(page, size, sortOrder);
        Page<CustomerResponse> results = salesService.searchCustomers(q, status, farmId, pageable);

        return ResponseEntity.ok(ApiResponse.success(results, "Instant customer search completed successfully"));
    }
}
