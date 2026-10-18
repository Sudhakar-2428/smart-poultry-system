package com.poultry.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

@SpringBootTest
public class AuditDatabaseTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    public void dumpFarmDataBreakdown() {
        System.out.println(">>> FARM BREAKDOWN <<<");
        
        System.out.println("\n--- ALL FARMS IN DB ---");
        List<Map<String, Object>> farms = jdbcTemplate.queryForList("SELECT id, name, farm_unique_id FROM farms");
        for (Map<String, Object> f : farms) {
            System.out.println("FARM: " + f);
        }

        System.out.println("\n--- LEDGER TRANSACTIONS ---");
        List<Map<String, Object>> txs = jdbcTemplate.queryForList("SELECT * FROM ledger_transactions");
        for (Map<String, Object> tx : txs) {
            System.out.println(tx);
        }

        System.out.println("\n--- VERIFYING TRANSACTION 21 BEFORE CLEANUP ---");
        List<Map<String, Object>> tx21List = jdbcTemplate.queryForList("SELECT * FROM ledger_transactions WHERE id = 21");
        if (tx21List.isEmpty()) {
            System.out.println("Transaction 21 does not exist or has already been removed.");
        } else {
            Map<String, Object> tx21 = tx21List.get(0);
            System.out.println("Found TX 21: " + tx21);
            
            Long id = ((Number) tx21.get("id")).longValue();
            Long farmId = tx21.get("farm_id") != null ? ((Number) tx21.get("farm_id")).longValue() : null;
            Double amount = ((Number) tx21.get("amount")).doubleValue();
            String desc = (String) tx21.get("description");
            String refType = (String) tx21.get("reference_type");
            Object refId = tx21.get("reference_id");
            String createdBy = (String) tx21.get("created_by");

            // Strict confirmation checks
            if (id == 21L 
                    && Long.valueOf(1L).equals(farmId) 
                    && Double.valueOf(500.0).equals(amount)
                    && desc != null && desc.contains("verified test")
                    && "MANUAL".equals(refType)
                    && refId == null) {
                System.out.println("CONFIRMED: Transaction 21 is the automated farm-isolation test transaction!");
                System.out.println("Proceeding to delete transaction 21...");

                int rowsDeleted = jdbcTemplate.update("DELETE FROM ledger_transactions WHERE id = 21");
                System.out.println("Rows deleted from ledger_transactions: " + rowsDeleted);

                int acctUpdated = jdbcTemplate.update("UPDATE ledger_accounts SET current_balance = 53955.0 WHERE id = 1 AND current_balance = 54455.0");
                System.out.println("Rows updated in ledger_accounts: " + acctUpdated);
            } else {
                throw new IllegalStateException("Transaction 21 did NOT match expected test parameters! Aborting deletion.");
            }
        }

        System.out.println("\n--- POST-CLEANUP VERIFICATION ---");
        // Verify Transaction 21 is completely gone
        Integer countTx21 = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ledger_transactions WHERE id = 21", Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(0, countTx21, "Transaction 21 must not exist in ledger_transactions");

        // Verify Farm 1, 2, 3
        for (long fId = 1; fId <= 3; fId++) {
            Map<String, Object> farmStats = jdbcTemplate.queryForMap(
                "SELECT " +
                "  COUNT(*) as tx_count, " +
                "  COALESCE(SUM(CASE WHEN transaction_type = 'INCOME' THEN amount ELSE 0 END), 0) as income, " +
                "  COALESCE(SUM(CASE WHEN transaction_type = 'EXPENSE' THEN amount ELSE 0 END), 0) as expense " +
                "FROM ledger_transactions WHERE farm_id = ?",
                fId
            );
            System.out.println("Farm " + fId + " Stats: " + farmStats);
            org.junit.jupiter.api.Assertions.assertEquals(0L, ((Number) farmStats.get("tx_count")).longValue(), "Farm " + fId + " transaction count must be 0");
            org.junit.jupiter.api.Assertions.assertEquals(0.0, ((Number) farmStats.get("income")).doubleValue(), 0.001, "Farm " + fId + " income must be 0");
            org.junit.jupiter.api.Assertions.assertEquals(0.0, ((Number) farmStats.get("expense")).doubleValue(), 0.001, "Farm " + fId + " expense must be 0");
        }

        // Verify Legacy quarantined records
        Map<String, Object> legacyStats = jdbcTemplate.queryForMap(
            "SELECT " +
            "  COUNT(*) as tx_count, " +
            "  COALESCE(SUM(CASE WHEN transaction_type = 'INCOME' THEN amount ELSE 0 END), 0) as income, " +
            "  COALESCE(SUM(CASE WHEN transaction_type = 'EXPENSE' THEN amount ELSE 0 END), 0) as expense " +
            "FROM ledger_transactions WHERE farm_id IS NULL"
        );
        System.out.println("Legacy (farm_id IS NULL) Stats: " + legacyStats);
        org.junit.jupiter.api.Assertions.assertEquals(20L, ((Number) legacyStats.get("tx_count")).longValue(), "Legacy quarantined records must be 20");
        org.junit.jupiter.api.Assertions.assertEquals(5155.0, ((Number) legacyStats.get("income")).doubleValue(), 0.001, "Legacy income must be 5155.0");
        org.junit.jupiter.api.Assertions.assertEquals(1200.0, ((Number) legacyStats.get("expense")).doubleValue(), 0.001, "Legacy expense must be 1200.0");

        // Verify Ledger Accounts
        List<Map<String, Object>> finalAccts = jdbcTemplate.queryForList("SELECT id, account_code, current_balance FROM ledger_accounts WHERE id = 1");
        System.out.println("Final Ledger Accounts: " + finalAccts);
        org.junit.jupiter.api.Assertions.assertEquals(53955.0, ((Number) finalAccts.get(0).get("current_balance")).doubleValue(), 0.001, "Account 1 balance must be restored to 53955.0");
    }
}
