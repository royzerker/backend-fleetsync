package com.fleetsync.dto.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;

/** Celular peruano de 9 dígitos, opcionalmente con {@code +51} (RN-02-06). {@code null} es válido. */
@Documented
@Pattern(regexp = "^(\\+51 ?)?9\\d{2} ?\\d{3} ?\\d{3}$")
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
public @interface PeruvianPhone {

    String message() default "El teléfono debe ser un celular peruano de 9 dígitos (opcionalmente con +51)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
