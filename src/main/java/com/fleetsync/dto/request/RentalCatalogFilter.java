package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

import com.fleetsync.entity.enums.Transmission;

/** Filtros del catálogo de alquiler (PRD-03 HU-03-09). Todos opcionales. */
public record RentalCatalogFilter(UUID categoryId, Transmission transmission, BigDecimal minRate, BigDecimal maxRate) {
}
