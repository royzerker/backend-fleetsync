package com.fleetsync.dto.request;

import java.util.Locale;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VehicleCategoryRequest(
        @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Z0-9_]+$", message = "Solo letras mayúsculas, números y guion bajo") String code,
        @NotBlank @Size(max = 60) String name,
        @Size(max = 255) String description) {
    public VehicleCategoryRequest {
        code = code == null ? null : code.trim().toUpperCase(Locale.ROOT);
        name = name == null ? null : name.trim();
    }
}
