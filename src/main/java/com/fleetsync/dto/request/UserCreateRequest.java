package com.fleetsync.dto.request;

import com.fleetsync.dto.validation.PeruvianPhone;
import com.fleetsync.dto.validation.ValidPassword;
import com.fleetsync.entity.enums.RoleCode;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Alta de usuario interno (PRD-01 HU-01-07). */
public record UserCreateRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Email @Size(max = 150) String email,
        @PeruvianPhone String phone,
        @NotNull RoleCode role,
        @ValidPassword String password) {

    public UserCreateRequest {
        email = email == null ? null : email.trim();
    }

    @Override
    public String toString() {
        return "UserCreateRequest[email=" + email + ", role=" + role + "]";
    }
}
