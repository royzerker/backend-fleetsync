package com.fleetsync.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VehicleBrandRequest(@NotBlank @Size(max = 60) String name) {
    public VehicleBrandRequest {
        name = name == null ? null : name.trim();
    }
}
