package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.PaymentMethod;
import com.poultry.backend.entity.ReferenceType;
import com.poultry.backend.entity.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface FinanceService {

    // --- Ledger Accounts ---
    LedgerAccountResponse createLedgerAccount(LedgerAccountRequest request);
    LedgerAccountResponse updateLedgerAccount(Long id, LedgerAccountRequest request);
    LedgerAccountResponse getLedgerAccountById(Long id);
    List<LedgerAccountResponse> getAllLedgerAccounts();

    // --- Income Categories ---
    IncomeCategoryResponse createIncomeCategory(IncomeCategoryRequest request);
    List<IncomeCategoryResponse> getAllIncomeCategories();

    // --- Expense Categories ---
    ExpenseCategoryResponse createExpenseCategory(ExpenseCategoryRequest request);
    List<ExpenseCategoryResponse> getAllExpenseCategories();

    // --- Ledger Transactions ---
    LedgerTransactionResponse createManualTransaction(LedgerTransactionRequest request);
    LedgerTransactionResponse getLedgerTransactionById(Long id);
    Page<LedgerTransactionResponse> searchLedgerTransactions(
            Long farmId,
            TransactionType transactionType,
            ReferenceType referenceType,
            Long ledgerAccountId,
            Long incomeCategoryId,
            Long expenseCategoryId,
            PaymentMethod paymentMethod,
            LocalDate startDate,
            LocalDate endDate,
            Double minAmount,
            Double maxAmount,
            Pageable pageable
    );

    default Page<LedgerTransactionResponse> searchLedgerTransactions(
            TransactionType transactionType,
            ReferenceType referenceType,
            Long ledgerAccountId,
            Long incomeCategoryId,
            Long expenseCategoryId,
            PaymentMethod paymentMethod,
            LocalDate startDate,
            LocalDate endDate,
            Double minAmount,
            Double maxAmount,
            Pageable pageable
    ) {
        return searchLedgerTransactions(null, transactionType, referenceType, ledgerAccountId, incomeCategoryId, expenseCategoryId, paymentMethod, startDate, endDate, minAmount, maxAmount, pageable);
    }

    // --- Reporting Service Interfaces ---
    Double getTotalIncome(Long farmId);
    default Double getTotalIncome() { return getTotalIncome(null); }

    Double getTotalExpense(Long farmId);
    default Double getTotalExpense() { return getTotalExpense(null); }

    Double getNetProfit(Long farmId);
    default Double getNetProfit() { return getNetProfit(null); }

    Double getMonthlyIncome(int year, int month, Long farmId);
    default Double getMonthlyIncome(int year, int month) { return getMonthlyIncome(year, month, null); }

    Double getMonthlyExpense(int year, int month, Long farmId);
    default Double getMonthlyExpense(int year, int month) { return getMonthlyExpense(year, month, null); }

    Double getCashFlow(LocalDate startDate, LocalDate endDate, Long farmId);
    default Double getCashFlow(LocalDate startDate, LocalDate endDate) { return getCashFlow(startDate, endDate, null); }

    Map<String, Double> getAccountBalances(Long farmId);
    default Map<String, Double> getAccountBalances() { return getAccountBalances(null); }

    Map<String, Double> getExpenseByCategory(Long farmId);
    default Map<String, Double> getExpenseByCategory() { return getExpenseByCategory(null); }

    Map<String, Double> getIncomeByCategory(Long farmId);
    default Map<String, Double> getIncomeByCategory() { return getIncomeByCategory(null); }
}
