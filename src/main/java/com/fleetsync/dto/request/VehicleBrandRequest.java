package com.fleetsync.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Alta/edición de marca (PRD-03 HU-03-01). */
public record VehicleBrandRequest(@NotBlank @Size(max = 60) String name) {

    public VehicleBrandRequest {
        name = name == null ? null : name.trim();
    }
}
