package com.fleetsync.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Marcar imagen como principal y/o cambiar su orden (PRD-03 HU-03-04). Campos opcionales. */
public record VehicleImageUpdateRequest(Boolean primary, @Min(0) @Max(999) Short sortOrder) {
}
