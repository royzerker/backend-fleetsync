package com.fleetsync.dto.request;

import com.fleetsync.entity.enums.VehicleStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cambio manual de estado operativo con motivo obligatorio (Fig. 19, PRD-03 HU-03-05). */
public record VehicleStatusChangeRequest(
        @NotNull VehicleStatus status,
        @NotBlank @Size(max = 255) String reason) {

    public VehicleStatusChangeRequest {
        reason = reason == null ? null : reason.trim();
    }
}
