package com.poultry.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

@SpringBootTest
public class ChickenDataInvestigationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void checkTablesWithFarmId() {
        List<Map<String, Object>> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.columns WHERE LOWER(column_name) = 'farm_id'"
        );
        for (Map<String, Object> t : tables) {
            System.out.println("FARM_ID TABLE: " + t.get("TABLE_NAME"));
        }
    }
}
