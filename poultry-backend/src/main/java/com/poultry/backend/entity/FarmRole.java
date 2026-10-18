package com.poultry.backend.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum FarmRole {
    PRIMARY_OWNER,
    CO_OWNER,
    FARM_MANAGER,
    FARM_OPERATIONS_MANAGER,
    MANAGER,
    SUPERVISOR,
    VETERINARIAN,
    ACCOUNTANT,
    INVENTORY_MANAGER,
    SALES_MANAGER,
    WORKER,
    VIEWER;

    @JsonCreator
    public static FarmRole fromString(String value) {
        if (value == null || value.isBlank()) {
            return WORKER;
        }
        String normalized = value.trim().toUpperCase().replace(" ", "_");
        try {
            return FarmRole.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            if ("FARM_OPERATIONS_MANAGER".equals(normalized) || "OPERATIONS_MANAGER".equals(normalized)) {
                return FARM_OPERATIONS_MANAGER;
            }
            if ("FARM_MANAGER".equals(normalized)) {
                return FARM_MANAGER;
            }
            if ("FINANCE_MANAGER".equals(normalized)) {
                return ACCOUNTANT;
            }
            return WORKER;
        }
    }
}

