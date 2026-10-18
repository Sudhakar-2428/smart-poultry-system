package com.poultry.backend.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum MasterDataStatus {
    ACTIVE,
    INACTIVE;

    @JsonCreator
    public static MasterDataStatus fromString(String value) {
        if (value == null || value.isBlank()) {
            return ACTIVE;
        }
        String clean = value.trim().toUpperCase();
        if (clean.equals("ENABLED") || clean.equals("TRUE") || clean.equals("1")) return ACTIVE;
        if (clean.equals("DISABLED") || clean.equals("FALSE") || clean.equals("0") || clean.equals("SUSPENDED")) return INACTIVE;
        try {
            return MasterDataStatus.valueOf(clean);
        } catch (IllegalArgumentException e) {
            return ACTIVE;
        }
    }
}
