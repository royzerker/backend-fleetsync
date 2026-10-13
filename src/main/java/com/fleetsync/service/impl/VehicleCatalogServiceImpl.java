package com.fleetsync.service.impl;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.VehicleBrandRequest;
import com.fleetsync.dto.request.VehicleCategoryRequest;
import com.fleetsync.dto.request.VehicleModelRequest;
import com.fleetsync.dto.response.FleetCatalogResponses.BrandResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.CategoryResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.ModelResponse;
import com.fleetsync.entity.VehicleBrand;
import com.fleetsync.entity.VehicleCategory;
import com.fleetsync.entity.VehicleModel;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.VehicleMapper;
import com.fleetsync.repository.VehicleBrandRepository;
import com.fleetsync.repository.VehicleCategoryRepository;
import com.fleetsync.repository.VehicleModelRepository;
import com.fleetsync.service.VehicleCatalogService;
import com.fleetsync.service.cache.RentalCatalogCache;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VehicleCatalogServiceImpl implements VehicleCatalogService {

    public static final String BRAND_ALREADY_EXISTS = "BRAND_ALREADY_EXISTS";
    public static final String MODEL_ALREADY_EXISTS = "MODEL_ALREADY_EXISTS";
    public static final String CATEGORY_ALREADY_EXISTS = "CATEGORY_ALREADY_EXISTS";

    private final VehicleBrandRepository brandRepository;
    private final VehicleModelRepository modelRepository;
    private final VehicleCategoryRepository categoryRepository;
    private final VehicleMapper mapper;
    private final RentalCatalogCache rentalCatalogCache;

    // ------------------------------------------------------------------ marcas

    @Override
    @Transactional(readOnly = true)
    public List<BrandResponse> listBrands() {
        Map<UUID, List<VehicleModel>> modelsByBrand = modelRepository.findAllByOrderByNameAsc().stream()
                .collect(Collectors.groupingBy(model -> model.getBrand().getId()));
        return brandRepository.findAllByOrderByNameAsc().stream()
                .map(brand -> mapper.toResponse(brand, modelsByBrand.getOrDefault(brand.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional
    public BrandResponse createBrand(VehicleBrandRequest request) {
        requireUniqueBrand(request.name(), null);
        VehicleBrand brand = new VehicleBrand();
        brand.setName(request.name());
        brandRepository.save(brand);
        return mapper.toResponse(brand, List.of());
    }

    @Override
    @Transactional
    public BrandResponse updateBrand(UUID id, VehicleBrandRequest request) {
        VehicleBrand brand = brandRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Marca", id));
        requireUniqueBrand(request.name(), id);
        brand.setName(request.name());
        rentalCatalogCache.invalidateAfterCommit();
        return mapper.toResponse(brand, modelRepository.findByBrandIdOrderByNameAsc(id));
    }

    private void requireUniqueBrand(String name, UUID currentId) {
        brandRepository.findByNameIgnoreCase(name)
                .filter(existing -> !existing.getId().equals(currentId))
                .ifPresent(existing -> {
                    throw new ConflictException(BRAND_ALREADY_EXISTS, "Ya existe la marca " + existing.getName() + ".");
                });
    }

    // ------------------------------------------------------------------ modelos

    @Override
    @Transactional(readOnly = true)
    public List<ModelResponse> listModels(UUID brandId) {
        List<VehicleModel> models = brandId != null
                ? modelRepository.findByBrandIdOrderByNameAsc(brandId)
                : modelRepository.findAllByOrderByNameAsc();
        return models.stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional
    public ModelResponse createModel(VehicleModelRequest request) {
        VehicleBrand brand = findBrand(request.brandId());
        requireUniqueModel(brand, request.name(), null);
        VehicleModel model = new VehicleModel();
        model.setBrand(brand);
        model.setName(request.name());
        modelRepository.save(model);
        return mapper.toResponse(model);
    }

    @Override
    @Transactional
    public ModelResponse updateModel(UUID id, VehicleModelRequest request) {
        VehicleModel model = modelRepository.findWithBrandById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Modelo", id));
        VehicleBrand brand = findBrand(request.brandId());
        requireUniqueModel(brand, request.name(), id);
        model.setBrand(brand);
        model.setName(request.name());
        rentalCatalogCache.invalidateAfterCommit();
        return mapper.toResponse(model);
    }

    private void requireUniqueModel(VehicleBrand brand, String name, UUID currentId) {
        modelRepository.findByBrandAndNameIgnoreCase(brand, name)
                .filter(existing -> !existing.getId().equals(currentId))
                .ifPresent(existing -> {
                    throw new ConflictException(MODEL_ALREADY_EXISTS,
                            "La marca " + brand.getName() + " ya tiene el modelo " + existing.getName() + ".");
                });
    }

    private VehicleBrand findBrand(UUID id) {
        return brandRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Marca", id));
    }

    // ------------------------------------------------------------------ categorías

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories() {
        return categoryRepository.findAllByOrderByNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    @Transactional
    public CategoryResponse createCategory(VehicleCategoryRequest request) {
        requireUniqueCategory(request.code(), null);
        VehicleCategory category = new VehicleCategory();
        apply(category, request);
        categoryRepository.save(category);
        return mapper.toResponse(category);
    }

    @Override
    @Transactional
    public CategoryResponse updateCategory(UUID id, VehicleCategoryRequest request) {
        VehicleCategory category = categoryRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Categoría", id));
        requireUniqueCategory(request.code(), id);
        apply(category, request);
        rentalCatalogCache.invalidateAfterCommit();
        return mapper.toResponse(category);
    }

    private void requireUniqueCategory(String code, UUID currentId) {
        categoryRepository.findByCode(code)
                .filter(existing -> !existing.getId().equals(currentId))
                .ifPresent(existing -> {
                    throw new ConflictException(CATEGORY_ALREADY_EXISTS, "Ya existe la categoría " + code + ".");
                });
    }

    private static void apply(VehicleCategory category, VehicleCategoryRequest request) {
        category.setCode(request.code());
        category.setName(request.name());
        category.setDescription(request.description() == null || request.description().isBlank()
                ? null : request.description().trim());
    }
}
