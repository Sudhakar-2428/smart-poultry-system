package com.poultry.backend.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum Breed {
    COUNTRY_CHICKEN,
    SIRUVEDAI,
    SIRUVIDAI,
    PERUVIDAI,
    CROSS,
    KATTUSEVAI,
    ASEEL,
    KADAKNATH,
    GIRIRAJA,
    GRAMAPRIYA,
    LEGHORN,
    RHODE_ISLAND_RED,
    ROSS_308,
    COBB_500,
    HUBBARD,
    PLYMOUTH_ROCK,
    BRAMA,
    SUSSEX,
    OTHER;

    @JsonCreator
    public static Breed fromValue(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String normalized = value.trim().toUpperCase().replace(" ", "_").replace("-", "_");
        if (normalized.equals("SIRUVIDAI") || normalized.equals("SIRUVEDAI")) {
            return SIRUVIDAI;
        }
        if (normalized.equals("PERUVIDAI") || normalized.equals("PERUVEDAI")) {
            return PERUVIDAI;
        }
        if (normalized.equals("CROSS") || normalized.equals("CROSS_BREED") || normalized.equals("CROSS_COUNTRY")) {
            return CROSS;
        }
        if (normalized.equals("WHITE_LEGHORN")) {
            return LEGHORN;
        }
        if (normalized.equals("BRAHMA")) {
            return BRAMA;
        }
        for (Breed b : Breed.values()) {
            if (b.name().equalsIgnoreCase(normalized)) {
                return b;
            }
        }
        return OTHER;
    }
}
