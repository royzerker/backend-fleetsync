package com.fleetsync.service;

import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.RentalCatalogFilter;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogDetailResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogItemResponse;

public interface RentalCatalogService {
    PageResponse<RentalCatalogItemResponse> list(RentalCatalogFilter filter, Pageable pageable);

    RentalCatalogDetailResponse get(UUID vehicleId);

    boolean isRentable(UUID vehicleId);
}
