package com.reservas.api.common.phone;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.ElementType.RECORD_COMPONENT;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * A phone the {@link PhoneFormat} accepts. Null and blank pass (use {@code @NotBlank} for required ones),
 * so the customer sees a single message per field. The message comes from the format.
 */
@Documented
@Constraint(validatedBy = ValidPhoneValidator.class)
@Target({FIELD, PARAMETER, RECORD_COMPONENT})
@Retention(RUNTIME)
public @interface ValidPhone {

    String message() default "El teléfono no es válido";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
