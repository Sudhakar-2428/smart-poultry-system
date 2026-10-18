package com.poultry.backend.entity;

import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.impl.SaleApprovalServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class FarmOperationsManagerRoleTest {

    @Test
    @DisplayName("FarmRole enum recognizes FARM_OPERATIONS_MANAGER and normalizes case/spaces/underscores")
    void testFarmRoleEnumAndConverter() {
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, FarmRole.valueOf("FARM_OPERATIONS_MANAGER"));
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, FarmRole.fromString("FARM_OPERATIONS_MANAGER"));
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, FarmRole.fromString("Farm Operations Manager"));
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, FarmRole.fromString("farm operations manager"));
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, FarmRole.fromString("farm_operations_manager"));
        assertEquals(FarmRole.FARM_OPERATIONS_MANAGER, FarmRole.fromString(" FARM_OPERATIONS_MANAGER "));
    }

    @Test
    @DisplayName("CustomUserDetails grants operational authorities but forbids PRIMARY_OWNER")
    void testCustomUserDetailsAuthorities() {
        User user = User.builder()
                .id(99L)
                .email("ops@farm.com")
                .password("hashed")
                .role(Role.USER)
                .isActive(true)
                .build();

        CustomUserDetails userDetails = new CustomUserDetails(user, "FARM_OPERATIONS_MANAGER");
        Collection<? extends GrantedAuthority> authorities = userDetails.getAuthorities();
        List<String> authNames = authorities.stream().map(GrantedAuthority::getAuthority).toList();

        // Must have FARM_OPERATIONS_MANAGER authority
        assertTrue(authNames.contains("ROLE_FARM_OPERATIONS_MANAGER"), "Must contain ROLE_FARM_OPERATIONS_MANAGER");
        
        // Must have operational authorities for existing controllers
        assertTrue(authNames.contains("ROLE_MANAGER"), "Must contain ROLE_MANAGER for operational modules");
        assertTrue(authNames.contains("ROLE_WORKER"), "Must contain ROLE_WORKER for worker modules");

        // Must NOT have owner authority
        assertFalse(authNames.contains("ROLE_PRIMARY_OWNER"), "Must NOT contain ROLE_PRIMARY_OWNER");
        assertFalse(authNames.contains("ROLE_CO_OWNER"), "Must NOT contain ROLE_CO_OWNER");
        assertFalse(authNames.contains("ROLE_SUPER_ADMIN"), "Must NOT contain ROLE_SUPER_ADMIN");
    }

    @Test
    @DisplayName("SaleApprovalService allows FARM_OPERATIONS_MANAGER to review/approve sale requests")
    void testSaleApprovalApproverRoles() {
        assertTrue(SaleApprovalServiceImpl.APPROVER_ROLES.contains(FarmRole.FARM_OPERATIONS_MANAGER),
                "SaleApprovalServiceImpl.APPROVER_ROLES must include FARM_OPERATIONS_MANAGER");
    }
}
