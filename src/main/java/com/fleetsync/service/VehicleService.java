package com.fleetsync.service;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import com.fleetsync.dto.request.VehicleCreateRequest;
import com.fleetsync.dto.request.VehicleFilter;
import com.fleetsync.dto.request.VehicleImageUpdateRequest;
import com.fleetsync.dto.request.VehicleStatusChangeRequest;
import com.fleetsync.dto.request.VehicleUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleImageResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleStatusHistoryResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleSummaryResponse;

/** Gestión interna de la flota (PRD-03 HU-03-02 a HU-03-08). */
public interface VehicleService {

    PageResponse<VehicleSummaryResponse> list(VehicleFilter filter, Pageable pageable);

    VehicleResponse get(UUID id);

    VehicleResponse create(VehicleCreateRequest request);

    VehicleResponse update(UUID id, VehicleUpdateRequest request);

    /** Baja lógica ({@code active = false}) o reactivación (HU-03-08). */
    VehicleResponse setActive(UUID id, boolean active);

    /** Cambio manual entre DISPONIBLE, MANTENIMIENTO y FUERA_DE_SERVICIO (HU-03-05). */
    VehicleResponse changeStatus(UUID id, VehicleStatusChangeRequest request);

    PageResponse<VehicleStatusHistoryResponse> statusHistory(UUID id, Pageable pageable);

    List<VehicleImageResponse> listImages(UUID vehicleId);

    List<VehicleImageResponse> uploadImage(UUID vehicleId, MultipartFile file);

    List<VehicleImageResponse> updateImage(UUID vehicleId, UUID imageId, VehicleImageUpdateRequest request);

    List<VehicleImageResponse> deleteImage(UUID vehicleId, UUID imageId);
}
