package com.fleetsync.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record VehicleImageUpdateRequest(Boolean primary, @Min(0) @Max(999) Short sortOrder) {
}
