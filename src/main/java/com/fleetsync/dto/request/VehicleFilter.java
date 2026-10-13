package com.fleetsync.dto.request;

import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

public record VehicleFilter(VehicleStatus status, UUID categoryId, UUID brandId, Boolean active, String q) {
}
