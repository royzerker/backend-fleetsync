package com.fleetsync.service;

import java.util.List;
import java.util.UUID;

import com.fleetsync.dto.request.VehicleBrandRequest;
import com.fleetsync.dto.request.VehicleCategoryRequest;
import com.fleetsync.dto.request.VehicleModelRequest;
import com.fleetsync.dto.response.FleetCatalogResponses.BrandResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.CategoryResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.ModelResponse;

/** Catálogos de marcas, modelos y categorías (PRD-03 HU-03-01). Solo alta y edición. */
public interface VehicleCatalogService {

    List<BrandResponse> listBrands();

    BrandResponse createBrand(VehicleBrandRequest request);

    BrandResponse updateBrand(UUID id, VehicleBrandRequest request);

    List<ModelResponse> listModels(UUID brandId);

    ModelResponse createModel(VehicleModelRequest request);

    ModelResponse updateModel(UUID id, VehicleModelRequest request);

    List<CategoryResponse> listCategories();

    CategoryResponse createCategory(VehicleCategoryRequest request);

    CategoryResponse updateCategory(UUID id, VehicleCategoryRequest request);
}
