package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface SalesService {

    // Customer CRM logic
    CustomerResponse createCustomer(CustomerRequest request, String currentUserEmail);
    default CustomerResponse createCustomer(CustomerRequest request) {
        return createCustomer(request, null);
    }

    CustomerResponse getCustomerById(Long id);

    CustomerResponse updateCustomer(Long id, CustomerRequest request);

    void deleteCustomer(Long id);

    Page<CustomerResponse> searchCustomers(String query, CustomerStatus status, Long farmId, Pageable pageable);
    default Page<CustomerResponse> searchCustomers(CustomerStatus status, Pageable pageable) {
        return searchCustomers(null, status, null, pageable);
    }

    // Sales Orders operations
    SalesOrderSummaryResponse convertToSummaryResponse(SalesOrder order);

    java.util.Map<String, Long> getSellableInventorySummary();

    SalesOrderResponse createSalesOrder(SalesOrderRequest request);

    SalesOrderResponse getSalesOrderById(Long id);

    SalesOrderResponse updateSalesOrder(Long id, SalesOrderRequest request);

    SalesOrderResponse updateOrderStatus(Long id, SalesOrderStatusRequest request);

    default Page<SalesOrderSummaryResponse> searchSalesOrders(
            Long customerId,
            SaleType saleType,
            PaymentStatus paymentStatus,
            SalesOrderStatus orderStatus,
            LocalDate orderDate,
            Long chickenId,
            Long eggBatchId,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    ) {
        return searchSalesOrders(null, customerId, saleType, paymentStatus, orderStatus, orderDate, chickenId, eggBatchId, startDate, endDate, pageable);
    }

    Page<SalesOrderSummaryResponse> searchSalesOrders(
            Long farmId,
            Long customerId,
            SaleType saleType,
            PaymentStatus paymentStatus,
            SalesOrderStatus orderStatus,
            LocalDate orderDate,
            Long chickenId,
            Long eggBatchId,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    );

    // Egg Inventory
    EggInventoryResponse getEggInventory();

    // Reports Integration hooks
    Double getTotalRevenue();

    Double getSalesByCustomer(Long customerId);

    Double getSalesByChicken(Long chickenId);

    Double getSalesByEggBatch(Long eggBatchId);

    Double getDailySales(LocalDate date);

    Double getMonthlySales(int year, int month);

    SalesAnalyticsResponse getSalesAnalytics(String period);

    List<com.poultry.backend.dto.SellableInventoryItemResponse> getSellableInventoryItems(
            String category,
            String eligibility,
            String breed,
            String gender,
            Double minWeight,
            Double maxWeight,
            String query
    );

    int cleanupExpiredSalesRecords(LocalDate cutoffDate);
    void deleteSalesOrder(Long id);
}
