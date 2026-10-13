package com.fleetsync.dto.request;

import com.fleetsync.dto.validation.PeruvianPhone;
import com.fleetsync.dto.validation.HasDocument;
import com.fleetsync.dto.validation.ValidDocument;
import com.fleetsync.dto.validation.ValidPassword;
import com.fleetsync.entity.enums.DocumentType;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Registro público de clientes (PRD-01 HU-01-01). No tiene campo de rol: el
 * registro siempre crea usuarios CLIENTE (RN-01-09).
 */
@ValidDocument
public record RegisterRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotNull DocumentType documentType,
        @NotBlank @Size(max = 20) String documentNumber,
        @NotBlank @Email @Size(max = 150) String email,
        @PeruvianPhone String phone,
        @ValidPassword String password,
        @NotBlank String passwordConfirmation) implements HasDocument {

    public RegisterRequest {
        email = email == null ? null : email.trim();
        documentNumber = documentNumber == null ? null : documentNumber.trim();
    }

    @AssertTrue(message = "Las contraseñas no coinciden")
    public boolean isPasswordConfirmed() {
        return password == null || password.equals(passwordConfirmation);
    }

    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", documentType=" + documentType + "]";
    }
}
