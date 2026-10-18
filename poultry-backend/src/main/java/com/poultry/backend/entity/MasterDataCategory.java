package com.poultry.backend.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum MasterDataCategory {
    BREED,
    FEED_TYPE,
    PAYMENT_METHOD,
    EXPENSE_CATEGORY,
    INCOME_CATEGORY,
    HEALTH_VACCINE,
    EGG_GRADE,
    UNIT_OF_MEASUREMENT,
    CUSTOMER_CATEGORY,
    SUPPLIER_CATEGORY,
    INVENTORY_CATEGORY,
    REFERENCE_LIST;

    @JsonCreator
    public static MasterDataCategory fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.trim().toUpperCase().replace("-", "_").replace(" ", "_");
        if (clean.equals("BREEDS") || clean.equals("CHICKEN_BREEDS")) return BREED;
        if (clean.equals("FEEDS") || clean.equals("FEED_TYPES")) return FEED_TYPE;
        if (clean.equals("PAYMENTS") || clean.equals("PAYMENT_METHODS")) return PAYMENT_METHOD;
        if (clean.equals("EXPENSES") || clean.equals("EXPENSE_CATEGORIES")) return EXPENSE_CATEGORY;
        if (clean.equals("INCOMES") || clean.equals("INCOME_CATEGORIES") || clean.equals("SALES_CATEGORIES")) return INCOME_CATEGORY;
        if (clean.equals("VACCINES") || clean.equals("HEALTH_VACCINES") || clean.equals("HEALTH")) return HEALTH_VACCINE;
        if (clean.equals("EGGS") || clean.equals("EGG_GRADES")) return EGG_GRADE;
        if (clean.equals("UNITS") || clean.equals("UNITS_OF_MEASUREMENT")) return UNIT_OF_MEASUREMENT;
        if (clean.equals("CUSTOMERS") || clean.equals("CUSTOMER_CATEGORIES")) return CUSTOMER_CATEGORY;
        if (clean.equals("SUPPLIERS") || clean.equals("SUPPLIER_CATEGORIES")) return SUPPLIER_CATEGORY;
        if (clean.equals("INVENTORY") || clean.equals("INVENTORY_CATEGORIES")) return INVENTORY_CATEGORY;
        if (clean.equals("REFERENCES") || clean.equals("REFERENCE_LISTS")) return REFERENCE_LIST;

        try {
            return MasterDataCategory.valueOf(clean);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
