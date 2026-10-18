package com.poultry.backend.util;

import com.poultry.backend.exception.ValidationException;

import java.util.regex.Pattern;

/**
 * Standardized Indian Phone Number Validation Utility for SmartPoultry.
 *
 * Rules:
 * - Exactly 10 digits
 * - Digits only (0-9)
 * - Format: ^[0-9]{10}$
 * - No country code (+91), no spaces, no dashes, no brackets
 */
public final class PhoneValidator {

    public static final String INDIAN_PHONE_REGEX = "^[0-9]{10}$";
    public static final String INDIAN_OPTIONAL_PHONE_REGEX = "^$|^[0-9]{10}$";
    public static final Pattern INDIAN_PHONE_PATTERN = Pattern.compile(INDIAN_PHONE_REGEX);
    public static final String DEFAULT_ERROR_MESSAGE = "Enter a valid 10-digit Indian mobile number.";

    private PhoneValidator() {
        // Utility class
    }

    /**
     * Checks if a phone number matches the 10-digit Indian mobile rule.
     * Spaces, letters, symbols, or country codes are NOT permitted.
     */
    public static boolean isValid(String phone) {
        if (phone == null) {
            return false;
        }
        return INDIAN_PHONE_PATTERN.matcher(phone).matches();
    }

    /**
     * Validates a phone number and throws a descriptive ValidationException if invalid.
     *
     * @param phone    The input phone number
     * @param required Whether the field is mandatory
     * @throws ValidationException if the phone number violates any validation rule
     */
    public static void validate(String phone, boolean required) {
        if (phone == null || phone.isEmpty() || phone.trim().isEmpty()) {
            if (required) {
                throw new ValidationException("Phone number is required.");
            }
            return;
        }

        if (phone.contains(" ") || !phone.matches("^[0-9]+$") || phone.length() != 10 || !INDIAN_PHONE_PATTERN.matcher(phone).matches()) {
            throw new ValidationException(DEFAULT_ERROR_MESSAGE);
        }
    }

    /**
     * Safely normalizes an existing phone string to a 10-digit Indian number if possible.
     * Strips '+91', spaces, hyphens, brackets, dots only when the resulting string is a valid 10-digit number.
     * Does NOT blindly truncate invalid values.
     *
     * @param phone The raw phone string
     * @return 10-digit string if safely convertible; otherwise original string
     */
    public static String safelyNormalize(String phone) {
        if (phone == null) {
            return null;
        }
        String clean = phone.trim();
        if (clean.isEmpty()) {
            return clean;
        }
        if (isValid(clean)) {
            return clean;
        }

        // Strip spaces, dashes, brackets, dots
        String stripped = clean.replaceAll("[\\s\\-\\(\\)\\.]", "");
        if (stripped.startsWith("+91")) {
            stripped = stripped.substring(3);
        } else if (stripped.startsWith("+")) {
            return clean; // foreign country codes, not convertible to Indian 10-digit
        } else if (stripped.startsWith("91") && stripped.length() == 12) {
            stripped = stripped.substring(2);
        } else if (stripped.startsWith("0") && stripped.length() == 11) {
            stripped = stripped.substring(1);
        }

        if (stripped.matches("^[0-9]{10}$")) {
            return stripped;
        }

        return clean;
    }

    public static String normalize(String phone) {
        return safelyNormalize(phone);
    }
}
