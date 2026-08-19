package com.poultry.backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Automatically detects and drops legacy CHECK constraints and converts ENUM columns to VARCHAR
 * across all poultry entity tables so that application workflow transitions succeed seamlessly.
 */
@Slf4j
@Component
@Order(1)
public class DatabaseConstraintCleanupRunner implements ApplicationRunner {

    @Autowired
    private DataSource dataSource;

    private static final List<String> TARGET_TABLES = List.of(
            "EGG_BATCHES", "BREEDING_PAIRS", "EGG_COLLECTIONS", "INCUBATOR_BATCHES", 
            "CHICKENS", "EGG_RECORDS", "NOTIFICATIONS", "CHICK_LIFECYCLE_NOTIFICATIONS"
    );

    @Override
    public void run(ApplicationArguments args) {
        log.info("Checking and cleaning legacy database CHECK constraints on poultry tables...");
        try (Connection conn = dataSource.getConnection()) {
            String dbProductName = conn.getMetaData().getDatabaseProductName();
            if (dbProductName != null && dbProductName.toLowerCase().contains("h2")) {
                cleanupH2ColumnsAndConstraints(conn);
            }
        } catch (Exception e) {
            log.warn("Database constraint cleanup note: {}", e.getMessage());
        }
    }

    private void cleanupH2ColumnsAndConstraints(Connection conn) {
        try (Statement stmt = conn.createStatement()) {
            // 1. Explicitly alter columns that might have old H2 ENUM types
            String[] alterStatements = new String[] {
                    "ALTER TABLE egg_batches ALTER COLUMN status VARCHAR(50)",
                    "ALTER TABLE egg_batches ALTER COLUMN purpose VARCHAR(50)",
                    "ALTER TABLE breeding_pairs ALTER COLUMN status VARCHAR(50)",
                    "ALTER TABLE breeding_pairs ALTER COLUMN breeding_purpose VARCHAR(50)",
                    "ALTER TABLE egg_collections ALTER COLUMN status VARCHAR(50)",
                    "ALTER TABLE notifications ALTER COLUMN type VARCHAR(50)",
                    "ALTER TABLE notifications ALTER COLUMN notification_type VARCHAR(50)",
                    "ALTER TABLE notifications ALTER COLUMN source_module VARCHAR(50)",
                    "ALTER TABLE notifications ALTER COLUMN recipient_role VARCHAR(50)",
                    "ALTER TABLE notifications ALTER COLUMN severity VARCHAR(50)"
            };

            for (String alterSql : alterStatements) {
                try {
                    stmt.execute(alterSql);
                } catch (Exception ignored) {
                    // Ignored if column already varchar or does not exist
                }
            }

            // 2. Query and drop any remaining CHECK constraints on target tables
            List<String[]> constraintsToDrop = new ArrayList<>();
            String sql = "SELECT CONSTRAINT_NAME, TABLE_NAME FROM INFORMATION_SCHEMA.CONSTRAINTS " +
                    "WHERE CONSTRAINT_TYPE = 'CHECK' AND UPPER(TABLE_NAME) IN ('" +
                    String.join("','", TARGET_TABLES) + "')";

            try (ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    String constraintName = rs.getString("CONSTRAINT_NAME");
                    String tableName = rs.getString("TABLE_NAME");
                    constraintsToDrop.add(new String[]{tableName, constraintName});
                }
            } catch (Exception queryEx) {
                log.debug("Fallback query for check constraints: {}", queryEx.getMessage());
            }

            for (String[] target : constraintsToDrop) {
                String tableName = target[0];
                String constraintName = target[1];
                try {
                    String dropSql = "ALTER TABLE " + tableName + " DROP CONSTRAINT " + constraintName;
                    stmt.execute(dropSql);
                    log.info("Dropped legacy CHECK constraint '{}' on table '{}'", constraintName, tableName);
                } catch (Exception dropEx) {
                    log.debug("Note dropping constraint {}: {}", constraintName, dropEx.getMessage());
                }
            }
        } catch (Exception ex) {
            log.warn("Could not complete H2 check constraint cleanup: {}", ex.getMessage());
        }
    }
}
