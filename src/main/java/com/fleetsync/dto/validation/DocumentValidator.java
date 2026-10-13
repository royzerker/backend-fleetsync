package com.fleetsync.dto.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class DocumentValidator implements ConstraintValidator<ValidDocument, HasDocument> {

    @Override
    public boolean isValid(HasDocument value, ConstraintValidatorContext context) {
        if (value == null || DocumentRules.isValid(value.documentType(), value.documentNumber())) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(DocumentRules.formatDescription(value.documentType()))
                .addPropertyNode("documentNumber")
                .addConstraintViolation();
        return false;
    }
}
