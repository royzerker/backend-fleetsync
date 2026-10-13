package com.fleetsync.dto.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fleetsync.dto.request.RegisterRequest;
import com.fleetsync.entity.enums.DocumentType;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** Validaciones de RN-01-02 (contraseña), RN-02-01 (documento) y RN-02-06 (teléfono). */
class RequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void register_validRequest_hasNoViolations() {
        assertThat(validator.validate(register(DocumentType.DNI, "45678912", "+51 987 654 321", "Clave2026", "Clave2026")))
                .isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "DNI, 4567891, false",
            "DNI, 45678912, true",
            "RUC, 20123456789, true",
            "RUC, 30123456789, false",
            "CE, 001234567, true",
            "PASAPORTE, AB12, false"
    })
    void documentRules_byType(DocumentType type, String number, boolean valid) {
        assertThat(DocumentRules.isValid(type, number)).isEqualTo(valid);
    }

    @Test
    void register_invalidDocument_reportsDocumentNumberField() {
        Set<String> fields = violatedFields(register(DocumentType.DNI, "123", null, "Clave2026", "Clave2026"));

        assertThat(fields).contains("documentNumber");
    }

    @ParameterizedTest
    @CsvSource({ "corta1", "solamenteletras", "12345678" })
    void register_weakPassword_isRejected(String password) {
        assertThat(violatedFields(register(DocumentType.DNI, "45678912", null, password, password)))
                .contains("password");
    }

    @Test
    void register_passwordMismatch_isRejected() {
        assertThat(violatedFields(register(DocumentType.DNI, "45678912", null, "Clave2026", "Clave2027")))
                .contains("passwordConfirmed");
    }

    @ParameterizedTest
    @CsvSource({ "12345", "887654321", "+52 987654321" })
    void register_invalidPhone_isRejected(String phone) {
        assertThat(violatedFields(register(DocumentType.DNI, "45678912", phone, "Clave2026", "Clave2026")))
                .contains("phone");
    }

    private static RegisterRequest register(DocumentType type, String number, String phone, String password,
            String confirmation) {
        return new RegisterRequest("Ana Quispe", type, number, "ana.quispe@mail.com", phone, password, confirmation);
    }

    private static Set<String> violatedFields(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }
}
