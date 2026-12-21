package com.reservas.api.common.phone;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Checks {@link ValidPhone} with the app's {@link PhoneFormat}, and explains how to write the number. */
public class ValidPhoneValidator implements ConstraintValidator<ValidPhone, String> {

    private final PhoneFormat phones;

    public ValidPhoneValidator(PhoneFormat phones) {
        this.phones = phones;
    }

    @Override
    public boolean isValid(String phone, ConstraintValidatorContext context) {
        if (phone == null || phone.isBlank() || phones.canonical(phone).isPresent()) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(phones.invalidMessage()).addConstraintViolation();
        return false;
    }
}
