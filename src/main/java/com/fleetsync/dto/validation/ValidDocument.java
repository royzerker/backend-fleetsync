package com.fleetsync.dto.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** Valida el número de documento según su tipo (RN-02-01). Se aplica a la clase del request. */
@Documented
@Constraint(validatedBy = DocumentValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidDocument {

    String message() default "Número de documento inválido";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
