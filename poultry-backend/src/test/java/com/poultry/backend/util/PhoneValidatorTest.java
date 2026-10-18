package com.poultry.backend.util;

import com.poultry.backend.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class PhoneValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "9876543210",
            "9123456789",
            "8123456789",
            "7012345678",
            "6345678901",
            "1234567890",
            "0987654321"
    })
    void testValidIndianPhoneNumbers(String phone) {
        assertTrue(PhoneValidator.isValid(phone), "Phone should be valid: " + phone);
        assertDoesNotThrow(() -> PhoneValidator.validate(phone, true));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "987654321",
            "98765432101",
            "987654321000000",
            "98765abc210",
            "+919876543210",
            "+91 9876543210",
            "98765 43210",
            "98765-43210",
            "(9876543210)",
            "abcdefghij",
            " 9876543210 "
    })
    void testInvalidIndianPhoneNumbers(String phone) {
        assertFalse(PhoneValidator.isValid(phone), "Phone should be invalid: " + phone);
        ValidationException ex = assertThrows(ValidationException.class, () -> PhoneValidator.validate(phone, true));
        assertEquals("Enter a valid 10-digit Indian mobile number.", ex.getMessage());
    }

    @Test
    void testRequiredPhoneValidation() {
        ValidationException exNull = assertThrows(ValidationException.class, () -> PhoneValidator.validate(null, true));
        assertEquals("Phone number is required.", exNull.getMessage());

        ValidationException exEmpty = assertThrows(ValidationException.class, () -> PhoneValidator.validate("", true));
        assertEquals("Phone number is required.", exEmpty.getMessage());

        ValidationException exBlank = assertThrows(ValidationException.class, () -> PhoneValidator.validate("   ", true));
        assertEquals("Phone number is required.", exBlank.getMessage());

        // When not required, null/empty should pass
        assertDoesNotThrow(() -> PhoneValidator.validate(null, false));
        assertDoesNotThrow(() -> PhoneValidator.validate("", false));
        assertDoesNotThrow(() -> PhoneValidator.validate("   ", false));
    }

    @Test
    void testSafeNormalization() {
        assertEquals("9876543210", PhoneValidator.safelyNormalize("+91 9876543210"));
        assertEquals("9876543210", PhoneValidator.safelyNormalize("+919876543210"));
        assertEquals("9876543210", PhoneValidator.safelyNormalize("98765 43210"));
        assertEquals("9876543210", PhoneValidator.safelyNormalize("98765-43210"));
        assertEquals("9876543210", PhoneValidator.safelyNormalize("(9876543210)"));
        assertEquals("9876543210", PhoneValidator.safelyNormalize("9876543210"));

        // Must NOT blindly truncate invalid values
        assertEquals("987654321000000", PhoneValidator.safelyNormalize("987654321000000"));
        assertEquals("987654321", PhoneValidator.safelyNormalize("987654321"));
        assertEquals("+1 (555) 019-2831", PhoneValidator.safelyNormalize("+1 (555) 019-2831"));
    }
}
