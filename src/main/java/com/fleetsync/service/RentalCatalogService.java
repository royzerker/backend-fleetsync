package com.fleetsync.service;

import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.RentalCatalogFilter;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogDetailResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogItemResponse;

/** Catálogo de vehículos alquilables (Fig. 10, PRD-03 HU-03-09 y RN-03-07). */
public interface RentalCatalogService {

    PageResponse<RentalCatalogItemResponse> list(RentalCatalogFilter filter, Pageable pageable);

    /** 404 si el vehículo no existe o no está disponible para alquilar. */
    RentalCatalogDetailResponse get(UUID vehicleId);

    /** ¿El vehículo cumple RN-03-07 hoy? Lo reutiliza PRD-06 al crear solicitudes. */
    boolean isRentable(UUID vehicleId);
}
