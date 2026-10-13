package com.fleetsync.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Alta/edición de modelo de una marca (PRD-03 HU-03-01). */
public record VehicleModelRequest(@NotNull UUID brandId, @NotBlank @Size(max = 60) String name) {

    public VehicleModelRequest {
        name = name == null ? null : name.trim();
    }
}
