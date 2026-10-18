package com.poultry.backend.validation;

import com.poultry.backend.util.PhoneValidator;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class IndianPhoneNumberValidator implements ConstraintValidator<IndianPhoneNumber, String> {

    private boolean required;

    @Override
    public void initialize(IndianPhoneNumber constraintAnnotation) {
        this.required = constraintAnnotation.required();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.trim().isEmpty()) {
            return !required;
        }

        return PhoneValidator.isValid(value);
    }
}
