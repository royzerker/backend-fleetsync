package com.fleetsync.dto.request;

import java.time.LocalDate;
import java.util.Locale;

import com.fleetsync.dto.validation.HasDocument;
import com.fleetsync.dto.validation.PeruvianPhone;
import com.fleetsync.dto.validation.ValidDocument;
import com.fleetsync.entity.enums.ClientPaymentStatus;
import com.fleetsync.entity.enums.ClientStatus;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.entity.enums.DocumentType;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Requests del módulo de clientes (PRD-02). */
public final class ClientRequests {

    private ClientRequests() {
    }

    /** Alta presencial (HU-02-02) y edición (HU-02-03). El tipo de cliente se deriva del documento. */
    @ValidDocument
    public record ClientSaveRequest(
            @NotNull DocumentType documentType,
            @NotBlank @Size(max = 20) String documentNumber,
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 150) String email,
            @PeruvianPhone String phone,
            @Size(max = 255) String address,
            @Size(max = 20) String driverLicenseNumber,
            LocalDate driverLicenseExpiry,
            @Size(max = 500) String notes) implements HasDocument {

        public ClientSaveRequest {
            documentNumber = documentNumber == null ? null : documentNumber.trim().toUpperCase(Locale.ROOT);
            fullName = fullName == null ? null : fullName.trim();
            email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
            phone = blankToNull(phone);
            address = blankToNull(address);
            driverLicenseNumber = blankToNull(driverLicenseNumber == null ? null : driverLicenseNumber.toUpperCase(Locale.ROOT));
            notes = blankToNull(notes);
        }
    }

    /** Bloquear, desbloquear o inactivar (HU-02-04). El motivo es obligatorio. */
    public record ClientStatusRequest(@NotNull ClientStatus status, @NotBlank @Size(max = 200) String reason) {

        public ClientStatusRequest {
            reason = reason == null ? null : reason.trim();
        }
    }

    /** "Mi perfil" del cliente (HU-02-06): solo contacto y licencia. */
    public record ClientProfileUpdateRequest(
            @PeruvianPhone String phone,
            @Size(max = 255) String address,
            @Size(max = 20) String driverLicenseNumber,
            LocalDate driverLicenseExpiry) {

        public ClientProfileUpdateRequest {
            phone = blankToNull(phone);
            address = blankToNull(address);
            driverLicenseNumber = blankToNull(driverLicenseNumber == null ? null : driverLicenseNumber.toUpperCase(Locale.ROOT));
        }
    }

    /** Filtros del listado (HU-02-01). Todos opcionales. */
    public record ClientFilter(String q, ClientStatus status, ClientPaymentStatus paymentStatus, ClientType clientType) {
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
