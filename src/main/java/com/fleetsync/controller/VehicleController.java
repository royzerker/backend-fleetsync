package com.fleetsync.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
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
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.service.VehicleService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

/** Gestión interna de vehículos (PRD-03 HU-03-02 a HU-03-08). */
@Tag(name = "Flota: vehículos")
@RestController
@RequestMapping("/api/v1/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    private final VehicleService vehicleService;

    @Operation(summary = "Listar vehículos", description = "Permiso: vehicle.read. Búsqueda `q` por placa, marca o modelo.")
    @PreAuthorize("hasAuthority('vehicle.read')")
    @GetMapping
    public PageResponse<VehicleSummaryResponse> list(
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID brandId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String q,
            @PageableDefault(sort = "plate", direction = Sort.Direction.ASC) Pageable pageable) {
        return vehicleService.list(new VehicleFilter(status, categoryId, brandId, active, q), pageable);
    }

    @Operation(summary = "Ver vehículo", description = "Permiso: vehicle.read.")
    @PreAuthorize("hasAuthority('vehicle.read')")
    @GetMapping("/{id}")
    public VehicleResponse get(@PathVariable UUID id) {
        return vehicleService.get(id);
    }

    @Operation(summary = "Registrar vehículo", description = "Permiso: vehicle.create.")
    @PreAuthorize("hasAuthority('vehicle.create')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleResponse create(@Valid @RequestBody VehicleCreateRequest request) {
        return vehicleService.create(request);
    }

    @Operation(summary = "Editar vehículo", description = "Permiso: vehicle.update. Requiere la `version` leída.")
    @PreAuthorize("hasAuthority('vehicle.update')")
    @PutMapping("/{id}")
    public VehicleResponse update(@PathVariable UUID id, @Valid @RequestBody VehicleUpdateRequest request) {
        return vehicleService.update(id, request);
    }

    @Operation(summary = "Dar de baja (baja lógica)", description = "Permiso: vehicle.delete.")
    @PreAuthorize("hasAuthority('vehicle.delete')")
    @DeleteMapping("/{id}")
    public VehicleResponse deactivate(@PathVariable UUID id) {
        return vehicleService.setActive(id, false);
    }

    @Operation(summary = "Reactivar o dar de baja", description = "Permiso: vehicle.delete. Body `{ \"active\": true }`.")
    @PreAuthorize("hasAuthority('vehicle.delete')")
    @PatchMapping("/{id}/active")
    public VehicleResponse setActive(@PathVariable UUID id, @Valid @RequestBody ActiveRequest request) {
        return vehicleService.setActive(id, request.active());
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    @Operation(summary = "Cambiar estado operativo", description = "Permiso: vehicle.change_status. Motivo obligatorio.")
    @PreAuthorize("hasAuthority('vehicle.change_status')")
    @PostMapping("/{id}/status")
    public VehicleResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody VehicleStatusChangeRequest request) {
        return vehicleService.changeStatus(id, request);
    }

    @Operation(summary = "Historial de estados", description = "Permiso: vehicle.read.")
    @PreAuthorize("hasAuthority('vehicle.read')")
    @GetMapping("/{id}/status-history")
    public PageResponse<VehicleStatusHistoryResponse> statusHistory(@PathVariable UUID id,
            @PageableDefault(size = 50, sort = "changedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return vehicleService.statusHistory(id, pageable);
    }

    @Operation(summary = "Listar imágenes", description = "Permiso: vehicle.read.")
    @PreAuthorize("hasAuthority('vehicle.read')")
    @GetMapping("/{id}/images")
    public List<VehicleImageResponse> listImages(@PathVariable UUID id) {
        return vehicleService.listImages(id);
    }

    @Operation(summary = "Subir imagen", description = "Permiso: vehicle.update. JPG, PNG o WebP; máximo 10 por vehículo.")
    @PreAuthorize("hasAuthority('vehicle.update')")
    @PostMapping(path = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public List<VehicleImageResponse> uploadImage(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return vehicleService.uploadImage(id, file);
    }

    @Operation(summary = "Marcar principal u ordenar imagen", description = "Permiso: vehicle.update.")
    @PreAuthorize("hasAuthority('vehicle.update')")
    @PatchMapping("/{id}/images/{imageId}")
    public List<VehicleImageResponse> updateImage(@PathVariable UUID id, @PathVariable UUID imageId,
            @Valid @RequestBody VehicleImageUpdateRequest request) {
        return vehicleService.updateImage(id, imageId, request);
    }

    @Operation(summary = "Eliminar imagen", description = "Permiso: vehicle.update.")
    @PreAuthorize("hasAuthority('vehicle.update')")
    @DeleteMapping("/{id}/images/{imageId}")
    public List<VehicleImageResponse> deleteImage(@PathVariable UUID id, @PathVariable UUID imageId) {
        return vehicleService.deleteImage(id, imageId);
    }
}
