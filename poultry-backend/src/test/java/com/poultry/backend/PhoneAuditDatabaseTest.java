package com.poultry.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import com.poultry.backend.util.PhoneValidator;

import java.util.List;
import java.util.Map;

@SpringBootTest
public class PhoneAuditDatabaseTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    public void auditAllPhoneNumbersInDatabase() {
        System.out.println("==================================================");
        System.out.println("AUDITING ALL PHONE NUMBER COLUMNS IN DATABASE");
        System.out.println("==================================================");

        List<Map<String, Object>> phoneCols = jdbcTemplate.queryForList(
                "SELECT TABLE_NAME, COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS " +
                        "WHERE TABLE_SCHEMA = 'PUBLIC' AND (" +
                        "LOWER(COLUMN_NAME) LIKE '%phone%' OR " +
                        "LOWER(COLUMN_NAME) LIKE '%mobile%' OR " +
                        "LOWER(COLUMN_NAME) LIKE '%contact%')"
        );

        System.out.println("Discovered columns:");
        for (Map<String, Object> col : phoneCols) {
            System.out.println(" - " + col.get("TABLE_NAME") + "." + col.get("COLUMN_NAME"));
        }

        System.out.println("\n--- USERS TABLE ---");
        try {
            List<Map<String, Object>> users = jdbcTemplate.queryForList("SELECT id, full_name, email, phone_number FROM users");
            for (Map<String, Object> u : users) {
                String phone = (String) u.get("phone_number");
                boolean valid = PhoneValidator.isValid(phone);
                System.out.println(String.format("User [id=%s, name=%s, email=%s] phone='%s' -> %s",
                        u.get("id"), u.get("full_name"), u.get("email"), phone, valid ? "VALID" : "INVALID"));
            }
        } catch (Exception e) {
            System.out.println("Error reading users: " + e.getMessage());
        }

        System.out.println("\n--- FARMS TABLE ---");
        try {
            List<Map<String, Object>> farms = jdbcTemplate.queryForList("SELECT id, name, phone FROM farms");
            for (Map<String, Object> f : farms) {
                String phone = (String) f.get("phone");
                boolean valid = PhoneValidator.isValid(phone);
                System.out.println(String.format("Farm [id=%s, name=%s] phone='%s' -> %s",
                        f.get("id"), f.get("name"), phone, valid ? "VALID" : (phone == null ? "NULL" : "INVALID")));
            }
        } catch (Exception e) {
            System.out.println("Error reading farms: " + e.getMessage());
        }

        System.out.println("\n--- CUSTOMERS TABLE ---");
        try {
            List<Map<String, Object>> customers = jdbcTemplate.queryForList("SELECT id, customer_name, phone_number, farm_id FROM customers");
            for (Map<String, Object> c : customers) {
                String phone = (String) c.get("phone_number");
                boolean valid = PhoneValidator.isValid(phone);
                System.out.println(String.format("Customer [id=%s, name=%s, farm=%s] phone='%s' -> %s",
                        c.get("id"), c.get("customer_name"), c.get("farm_id"), phone, valid ? "VALID" : (phone == null ? "NULL" : "INVALID")));
            }
        } catch (Exception e) {
            System.out.println("Error reading customers: " + e.getMessage());
        }

        System.out.println("\n--- FEED_SUPPLIERS TABLE ---");
        try {
            List<Map<String, Object>> suppliers = jdbcTemplate.queryForList("SELECT id, supplier_name, phone_number, contact_person FROM feed_suppliers");
            for (Map<String, Object> s : suppliers) {
                String phone = (String) s.get("phone_number");
                boolean valid = PhoneValidator.isValid(phone);
                System.out.println(String.format("FeedSupplier [id=%s, name=%s, contact=%s] phone='%s' -> %s",
                        s.get("id"), s.get("supplier_name"), s.get("contact_person"), phone, valid ? "VALID" : (phone == null ? "NULL" : "INVALID")));
            }
        } catch (Exception e) {
            System.out.println("Error reading feed_suppliers: " + e.getMessage());
        }

        System.out.println("\n--- WORKER_INVITATIONS TABLE ---");
        try {
            List<Map<String, Object>> invites = jdbcTemplate.queryForList("SELECT id, worker_name, email, phone_number, status FROM worker_invitations");
            for (Map<String, Object> inv : invites) {
                String phone = (String) inv.get("phone_number");
                boolean valid = PhoneValidator.isValid(phone);
                System.out.println(String.format("WorkerInvitation [id=%s, name=%s, email=%s, status=%s] phone='%s' -> %s",
                        inv.get("id"), inv.get("worker_name"), inv.get("email"), inv.get("status"), phone, valid ? "VALID" : "INVALID"));
            }
        } catch (Exception e) {
            System.out.println("Error reading worker_invitations: " + e.getMessage());
        }

        System.out.println("\n--- CHICKENS TABLE (supplier_contact) ---");
        try {
            List<Map<String, Object>> chickens = jdbcTemplate.queryForList("SELECT id, tag_number, supplier_contact FROM chickens WHERE supplier_contact IS NOT NULL");
            for (Map<String, Object> ch : chickens) {
                System.out.println(String.format("Chicken [id=%s, tag=%s] supplier_contact='%s'",
                        ch.get("id"), ch.get("tag_number"), ch.get("supplier_contact")));
            }
        } catch (Exception e) {
            System.out.println("Error reading chickens: " + e.getMessage());
        }

        System.out.println("==================================================");
    }
}
