package com.fleetsync.mapper;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.dto.response.FleetCatalogResponses.BrandResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.CategoryResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.ModelResponse;
import com.fleetsync.dto.response.FleetCatalogResponses.ModelSummary;
import com.fleetsync.dto.response.VehicleResponses.DocumentAlert;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogDetailResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogItemResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleImageResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleStatusHistoryResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleSummaryResponse;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleBrand;
import com.fleetsync.entity.VehicleCategory;
import com.fleetsync.entity.VehicleImage;
import com.fleetsync.entity.VehicleModel;
import com.fleetsync.entity.VehicleStatusHistory;

/**
 * Conversión de entidades de flota a DTOs. Requiere modelo, marca y categoría
 * cargados (consultas con {@code @EntityGraph}).
 */
@Component
public class VehicleMapper {

    private final Clock clock;
    private final int documentAlertDays;

    public VehicleMapper(Clock clock, FleetsyncProperties properties) {
        this.clock = clock;
        this.documentAlertDays = properties.alerts().documentExpiryDays();
    }

    // ------------------------------------------------------------------ catálogos

    public BrandResponse toResponse(VehicleBrand brand, List<VehicleModel> models) {
        return new BrandResponse(brand.getId(), brand.getName(),
                models.stream().map(m -> new ModelSummary(m.getId(), m.getName())).toList());
    }

    public ModelResponse toResponse(VehicleModel model) {
        return new ModelResponse(model.getId(), model.getBrand().getId(), model.getBrand().getName(), model.getName());
    }

    public CategoryResponse toResponse(VehicleCategory category) {
        return new CategoryResponse(category.getId(), category.getCode(), category.getName(), category.getDescription());
    }

    // ------------------------------------------------------------------ vehículos

    public VehicleSummaryResponse toSummary(Vehicle vehicle, String primaryImageUrl) {
        return new VehicleSummaryResponse(
                vehicle.getId(),
                vehicle.getPlate(),
                vehicle.getModel().getBrand().getName(),
                vehicle.getModel().getName(),
                vehicle.getManufactureYear(),
                vehicle.getCategory().getName(),
                vehicle.getStatus(),
                vehicle.getDailyRate(),
                vehicle.getMileageKm(),
                vehicle.isActive(),
                nextDocumentExpiry(vehicle),
                documentAlert(vehicle),
                primaryImageUrl);
    }

    public VehicleResponse toResponse(Vehicle vehicle, List<VehicleImage> images) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getPlate(),
                vehicle.getVin(),
                vehicle.getModel().getBrand().getId(),
                vehicle.getModel().getBrand().getName(),
                vehicle.getModel().getId(),
                vehicle.getModel().getName(),
                vehicle.getCategory().getId(),
                vehicle.getCategory().getName(),
                vehicle.getManufactureYear(),
                vehicle.getColor(),
                vehicle.getFuelType(),
                vehicle.getTransmission(),
                vehicle.getSeats(),
                vehicle.getMileageKm(),
                vehicle.getDailyRate(),
                vehicle.getStatus(),
                vehicle.getGpsDeviceId(),
                vehicle.getCurrentLatitude(),
                vehicle.getCurrentLongitude(),
                vehicle.getLastLocationAt(),
                vehicle.getInsurancePolicy(),
                vehicle.getInsuranceExpiry(),
                vehicle.getTechnicalReviewExpiry(),
                vehicle.getSoatExpiry(),
                documentAlert(vehicle),
                vehicle.isActive(),
                vehicle.getVersion(),
                vehicle.getCreatedAt(),
                vehicle.getUpdatedAt(),
                images.stream().map(this::toResponse).toList());
    }

    public VehicleImageResponse toResponse(VehicleImage image) {
        return new VehicleImageResponse(image.getId(), image.getImageUrl(), image.isPrimary(), image.getSortOrder());
    }

    public VehicleStatusHistoryResponse toResponse(VehicleStatusHistory history) {
        return new VehicleStatusHistoryResponse(
                history.getId(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getReason(),
                history.getChangedBy() != null ? history.getChangedBy().getFullName() : null,
                history.getChangedAt());
    }

    // ------------------------------------------------------------------ catálogo de alquiler

    public RentalCatalogItemResponse toCatalogItem(Vehicle vehicle, String primaryImageUrl) {
        return new RentalCatalogItemResponse(
                vehicle.getId(),
                vehicle.getModel().getBrand().getName(),
                vehicle.getModel().getName(),
                vehicle.getManufactureYear(),
                vehicle.getCategory().getCode(),
                vehicle.getCategory().getName(),
                vehicle.getTransmission(),
                vehicle.getFuelType(),
                vehicle.getSeats(),
                vehicle.getDailyRate(),
                primaryImageUrl);
    }

    public RentalCatalogDetailResponse toCatalogDetail(Vehicle vehicle, List<VehicleImage> images) {
        return new RentalCatalogDetailResponse(
                vehicle.getId(),
                vehicle.getModel().getBrand().getName(),
                vehicle.getModel().getName(),
                vehicle.getManufactureYear(),
                vehicle.getCategory().getCode(),
                vehicle.getCategory().getName(),
                vehicle.getTransmission(),
                vehicle.getFuelType(),
                vehicle.getSeats(),
                vehicle.getColor(),
                vehicle.getDailyRate(),
                images.stream().map(this::toResponse).toList());
    }

    // ------------------------------------------------------------------ documentos

    /** Vencimiento más próximo entre SOAT, revisión técnica y seguro. */
    public LocalDate nextDocumentExpiry(Vehicle vehicle) {
        return Stream.of(vehicle.getSoatExpiry(), vehicle.getTechnicalReviewExpiry(), vehicle.getInsuranceExpiry())
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    /** EXPIRED si algún documento venció; EXPIRING si vence en ≤ DOCUMENT_EXPIRY_ALERT_DAYS días. */
    public DocumentAlert documentAlert(Vehicle vehicle) {
        LocalDate next = nextDocumentExpiry(vehicle);
        if (next == null) {
            return DocumentAlert.OK;
        }
        LocalDate today = LocalDate.now(clock);
        if (next.isBefore(today)) {
            return DocumentAlert.EXPIRED;
        }
        return next.isAfter(today.plusDays(documentAlertDays)) ? DocumentAlert.OK : DocumentAlert.EXPIRING;
    }
}
