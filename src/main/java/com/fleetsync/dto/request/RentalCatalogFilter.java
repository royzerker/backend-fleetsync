package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

import com.fleetsync.entity.enums.Transmission;

public record RentalCatalogFilter(UUID categoryId, Transmission transmission, BigDecimal minRate, BigDecimal maxRate) {
}
