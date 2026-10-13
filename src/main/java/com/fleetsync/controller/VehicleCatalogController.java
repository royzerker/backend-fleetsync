package com.fleetsync.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.VehicleBrandRequest;
import com.fleetsync.dto.request.VehicleCategoryRequest;
import com.fleetsync.dto.request.VehicleModelRequest;
import com.fleetsync.dto.response.FleetCatalogResponses.BrandResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.CategoryResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.ModelResponse;
import com.fleetsync.service.VehicleCatalogService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Catálogos de marcas, modelos y categorías (PRD-03 HU-03-01). */
@Tag(name = "Flota: catálogos")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class VehicleCatalogController {

    private final VehicleCatalogService catalogService;

    @Operation(summary = "Listar marcas con sus modelos", description = "Permiso: vehicle_catalog.read.")
    @PreAuthorize("hasAuthority('vehicle_catalog.read')")
    @GetMapping("/vehicle-brands")
    public List<BrandResponse> listBrands() {
        return catalogService.listBrands();
    }

    @Operation(summary = "Crear marca", description = "Permiso: vehicle_catalog.manage.")
    @PreAuthorize("hasAuthority('vehicle_catalog.manage')")
    @PostMapping("/vehicle-brands")
    @ResponseStatus(HttpStatus.CREATED)
    public BrandResponse createBrand(@Valid @RequestBody VehicleBrandRequest request) {
        return catalogService.createBrand(request);
    }

    @Operation(summary = "Editar marca", description = "Permiso: vehicle_catalog.manage.")
    @PreAuthorize("hasAuthority('vehicle_catalog.manage')")
    @PutMapping("/vehicle-brands/{id}")
    public BrandResponse updateBrand(@PathVariable UUID id, @Valid @RequestBody VehicleBrandRequest request) {
        return catalogService.updateBrand(id, request);
    }

    @Operation(summary = "Listar modelos", description = "Permiso: vehicle_catalog.read. Filtro opcional por marca.")
    @PreAuthorize("hasAuthority('vehicle_catalog.read')")
    @GetMapping("/vehicle-models")
    public List<ModelResponse> listModels(@RequestParam(required = false) UUID brandId) {
        return catalogService.listModels(brandId);
    }

    @Operation(summary = "Crear modelo", description = "Permiso: vehicle_catalog.manage.")
    @PreAuthorize("hasAuthority('vehicle_catalog.manage')")
    @PostMapping("/vehicle-models")
    @ResponseStatus(HttpStatus.CREATED)
    public ModelResponse createModel(@Valid @RequestBody VehicleModelRequest request) {
        return catalogService.createModel(request);
    }

    @Operation(summary = "Editar modelo", description = "Permiso: vehicle_catalog.manage.")
    @PreAuthorize("hasAuthority('vehicle_catalog.manage')")
    @PutMapping("/vehicle-models/{id}")
    public ModelResponse updateModel(@PathVariable UUID id, @Valid @RequestBody VehicleModelRequest request) {
        return catalogService.updateModel(id, request);
    }

    @Operation(summary = "Listar categorías",
            description = "Permiso: vehicle_catalog.read o rental.browse (filtro del catálogo de alquiler).")
    @PreAuthorize("hasAnyAuthority('vehicle_catalog.read', 'rental.browse')")
    @GetMapping("/vehicle-categories")
    public List<CategoryResponse> listCategories() {
        return catalogService.listCategories();
    }

    @Operation(summary = "Crear categoría", description = "Permiso: vehicle_catalog.manage.")
    @PreAuthorize("hasAuthority('vehicle_catalog.manage')")
    @PostMapping("/vehicle-categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse createCategory(@Valid @RequestBody VehicleCategoryRequest request) {
        return catalogService.createCategory(request);
    }

    @Operation(summary = "Editar categoría", description = "Permiso: vehicle_catalog.manage.")
    @PreAuthorize("hasAuthority('vehicle_catalog.manage')")
    @PutMapping("/vehicle-categories/{id}")
    public CategoryResponse updateCategory(@PathVariable UUID id, @Valid @RequestBody VehicleCategoryRequest request) {
        return catalogService.updateCategory(id, request);
    }
}
