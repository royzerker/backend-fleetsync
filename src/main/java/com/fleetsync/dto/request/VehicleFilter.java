package com.fleetsync.dto.request;

import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

/** Filtros del listado interno de vehículos (PRD-03 HU-03-07). Todos opcionales. */
public record VehicleFilter(VehicleStatus status, UUID categoryId, UUID brandId, Boolean active, String q) {
}
