package com.fleetsync.dto.response;

import java.util.List;
import java.util.UUID;

/** Respuestas de los catálogos de flota (PRD-03 HU-03-01). */
public final class FleetCatalogResponses {

    private FleetCatalogResponses() {
    }

    public record ModelSummary(UUID id, String name) {
    }

    public record BrandResponse(UUID id, String name, List<ModelSummary> models) {
    }

    public record ModelResponse(UUID id, UUID brandId, String brandName, String name) {
    }

    public record CategoryResponse(UUID id, String code, String name, String description) {
    }
}
