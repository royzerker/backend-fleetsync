package com.fleetsync.controller;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.RentalCatalogFilter;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogDetailResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogItemResponse;
import com.fleetsync.entity.enums.Transmission;
import com.fleetsync.service.RentalCatalogService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Catálogo de vehículos disponibles para alquilar (Fig. 10, PRD-03 HU-03-09). */
@Tag(name = "Catálogo de alquiler")
@RestController
@RequestMapping("/api/v1/rental-catalog/vehicles")
@RequiredArgsConstructor
public class RentalCatalogController {

    private final RentalCatalogService rentalCatalogService;

    @Operation(summary = "Vehículos disponibles",
            description = "Permiso: rental.browse. Orden por precio (`sort=dailyRate,asc|desc`). Sin placa, VIN, GPS ni seguros.")
    @PreAuthorize("hasAuthority('rental.browse')")
    @GetMapping
    public PageResponse<RentalCatalogItemResponse> list(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) Transmission transmission,
            @RequestParam(required = false) BigDecimal minRate,
            @RequestParam(required = false) BigDecimal maxRate,
            @PageableDefault(size = 12) Pageable pageable) {
        return rentalCatalogService.list(new RentalCatalogFilter(categoryId, transmission, minRate, maxRate), pageable);
    }

    @Operation(summary = "Detalle de un vehículo disponible", description = "Permiso: rental.browse.")
    @PreAuthorize("hasAuthority('rental.browse')")
    @GetMapping("/{id}")
    public RentalCatalogDetailResponse get(@PathVariable UUID id) {
        return rentalCatalogService.get(id);
    }
}
