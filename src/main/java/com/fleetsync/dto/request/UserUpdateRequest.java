package com.fleetsync.dto.request;

import com.fleetsync.dto.validation.PeruvianPhone;
import com.fleetsync.entity.enums.RoleCode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @NotBlank @Size(max = 150) String fullName,
        @PeruvianPhone String phone,
        @NotNull RoleCode role) {
}
