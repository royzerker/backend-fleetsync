package com.fleetsync.dto.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Política de contraseñas (RN-01-02): 8 a 72 caracteres, al menos una letra y un número. */
@Documented
@NotBlank
@Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$")
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPassword {

    String message() default "La contraseña debe tener entre 8 y 72 caracteres e incluir al menos una letra y un número";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
