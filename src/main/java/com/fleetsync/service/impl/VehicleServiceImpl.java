package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fleetsync.dto.request.VehicleCreateRequest;
import com.fleetsync.dto.request.VehicleFilter;
import com.fleetsync.dto.request.VehicleImageUpdateRequest;
import com.fleetsync.dto.request.VehicleRules.VehicleData;
import com.fleetsync.dto.request.VehicleStatusChangeRequest;
import com.fleetsync.dto.request.VehicleUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleImageResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleStatusHistoryResponse;
import com.fleetsync.dto.response.VehicleResponses.VehicleSummaryResponse;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleImage;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.FuelType;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.entity.enums.Transmission;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.GlobalExceptionHandler;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.VehicleMapper;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.VehicleCategoryRepository;
import com.fleetsync.repository.VehicleImageRepository;
import com.fleetsync.repository.VehicleModelRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.VehicleStatusHistoryRepository;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.StorageService;
import com.fleetsync.service.VehicleService;
import com.fleetsync.service.VehicleStatusService;
import com.fleetsync.service.cache.RentalCatalogCache;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VehicleServiceImpl implements VehicleService {

    public static final String PLATE_ALREADY_EXISTS = "PLATE_ALREADY_EXISTS";
    public static final String VIN_ALREADY_EXISTS = "VIN_ALREADY_EXISTS";
    public static final String GPS_DEVICE_ALREADY_ASSIGNED = "GPS_DEVICE_ALREADY_ASSIGNED";
    public static final String INVALID_MANUFACTURE_YEAR = "INVALID_MANUFACTURE_YEAR";
    public static final String INVALID_INITIAL_STATUS = "INVALID_INITIAL_STATUS";
    public static final String MILEAGE_DECREASE_NOT_ALLOWED = "MILEAGE_DECREASE_NOT_ALLOWED";
    public static final String VEHICLE_IN_USE = "VEHICLE_IN_USE";
    public static final String VEHICLE_INACTIVE = "VEHICLE_INACTIVE";
    public static final String VEHICLE_HAS_PENDING_CONTRACT = "VEHICLE_HAS_PENDING_CONTRACT";
    public static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";
    public static final String IMAGE_LIMIT_REACHED = "IMAGE_LIMIT_REACHED";

    /** Estados que se pueden asignar manualmente (RN-03-04: ALQUILADO solo con contratos). */
    private static final Set<VehicleStatus> MANUAL_STATUSES =
            EnumSet.of(VehicleStatus.DISPONIBLE, VehicleStatus.MANTENIMIENTO, VehicleStatus.FUERA_DE_SERVICIO);
    private static final Set<ContractStatus> OPEN_CONTRACTS =
            EnumSet.of(ContractStatus.PENDIENTE, ContractStatus.ACTIVO, ContractStatus.VENCIDO);
    private static final int MAX_IMAGES = 10;
    private static final String VEHICLE_ENTITY = "vehicle";

    private final VehicleRepository vehicleRepository;
    private final VehicleModelRepository modelRepository;
    private final VehicleCategoryRepository categoryRepository;
    private final VehicleImageRepository imageRepository;
    private final VehicleStatusHistoryRepository historyRepository;
    private final ContractRepository contractRepository;
    private final VehicleStatusService vehicleStatusService;
    private final StorageService storageService;
    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;
    private final RentalCatalogCache rentalCatalogCache;
    private final VehicleMapper mapper;
    private final Clock clock;

    // ------------------------------------------------------------------ consulta

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VehicleSummaryResponse> list(VehicleFilter filter, Pageable pageable) {
        Page<Vehicle> page = vehicleRepository.findAll(toSpecification(filter), pageable);
        Map<UUID, String> primaryImages = primaryImageUrls(page.getContent().stream().map(Vehicle::getId).toList());
        return PageResponse.from(page, vehicle -> mapper.toSummary(vehicle, primaryImages.get(vehicle.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleResponse get(UUID id) {
        return toResponse(findVehicle(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VehicleStatusHistoryResponse> statusHistory(UUID id, Pageable pageable) {
        findVehicle(id);
        return PageResponse.from(historyRepository.findByVehicleId(id, pageable), mapper::toResponse);
    }

    // ------------------------------------------------------------------ alta y edición

    @Override
    @Transactional
    public VehicleResponse create(VehicleCreateRequest request) {
        VehicleStatus initialStatus = request.initialStatus() != null ? request.initialStatus() : VehicleStatus.DISPONIBLE;
        if (!MANUAL_STATUSES.contains(initialStatus)) {
            throw new BusinessRuleException(INVALID_INITIAL_STATUS,
                    "Un vehículo nuevo no puede registrarse como ALQUILADO.");
        }
        if (vehicleRepository.existsByPlate(request.plate())) {
            throw new ConflictException(PLATE_ALREADY_EXISTS, "Ya existe un vehículo con la placa " + request.plate() + ".");
        }
        if (request.vin() != null && vehicleRepository.existsByVin(request.vin())) {
            throw new ConflictException(VIN_ALREADY_EXISTS, "Ya existe un vehículo con ese VIN.");
        }
        if (request.gpsDeviceId() != null && vehicleRepository.existsByGpsDeviceId(request.gpsDeviceId())) {
            throw gpsAlreadyAssigned();
        }

        Vehicle vehicle = new Vehicle();
        vehicle.setPlate(request.plate());
        vehicle.setStatus(initialStatus);
        applyData(vehicle, request);
        vehicle.setFuelType(request.fuelType() != null ? request.fuelType() : FuelType.GASOLINA);
        vehicle.setTransmission(request.transmission() != null ? request.transmission() : Transmission.MANUAL);
        vehicle.setSeats(request.seats() != null ? request.seats().shortValue() : 5);
        vehicle.setMileageKm(request.mileageKm() != null ? request.mileageKm() : 0);
        vehicleRepository.save(vehicle);

        UUID actorId = currentUserProvider.currentUserId();
        vehicleStatusService.recordInitialStatus(vehicle, actorId);
        auditService.record(AuditAction.CREATE, VEHICLE_ENTITY, vehicle.getId(), null,
                values("plate", vehicle.getPlate(), "dailyRate", vehicle.getDailyRate(), "status", initialStatus));
        rentalCatalogCache.invalidateAfterCommit();
        return toResponse(vehicle);
    }

    @Override
    @Transactional
    public VehicleResponse update(UUID id, VehicleUpdateRequest request) {
        Vehicle vehicle = findVehicle(id);
        if (!vehicle.getVersion().equals(request.version())) {
            throw new ConflictException(GlobalExceptionHandler.CONCURRENT_MODIFICATION,
                    "El vehículo fue modificado por otro usuario. Recarga los datos e inténtalo de nuevo.");
        }
        if (request.vin() != null && vehicleRepository.existsByVinAndIdNot(request.vin(), id)) {
            throw new ConflictException(VIN_ALREADY_EXISTS, "Ya existe un vehículo con ese VIN.");
        }
        if (request.gpsDeviceId() != null && vehicleRepository.existsByGpsDeviceIdAndIdNot(request.gpsDeviceId(), id)) {
            throw gpsAlreadyAssigned();
        }
        boolean mileageDecreases = request.mileageKm() < vehicle.getMileageKm();
        if (mileageDecreases && currentUserProvider.get().role() != RoleCode.ADMINISTRADOR) {
            throw new BusinessRuleException(MILEAGE_DECREASE_NOT_ALLOWED,
                    "El kilometraje no puede disminuir. Solo un administrador puede corregirlo.");
        }

        var before = values("dailyRate", vehicle.getDailyRate(), "mileageKm", vehicle.getMileageKm());
        applyData(vehicle, request);
        vehicle.setFuelType(request.fuelType());
        vehicle.setTransmission(request.transmission());
        vehicle.setSeats(request.seats().shortValue());
        vehicle.setMileageKm(request.mileageKm());
        var after = values("dailyRate", vehicle.getDailyRate(), "mileageKm", vehicle.getMileageKm());
        if (!before.equals(after) || mileageDecreases) {
            auditService.record(AuditAction.UPDATE, VEHICLE_ENTITY, vehicle.getId(), before, after);
        }
        rentalCatalogCache.invalidateAfterCommit();
        vehicleRepository.flush(); // incrementa la versión antes de responder
        return toResponse(vehicle);
    }

    @Override
    @Transactional
    public VehicleResponse setActive(UUID id, boolean active) {
        Vehicle vehicle = findVehicle(id);
        if (vehicle.isActive() == active) {
            return toResponse(vehicle);
        }
        if (!active && (vehicle.getStatus() == VehicleStatus.ALQUILADO
                || contractRepository.existsByVehicleIdAndStatusIn(id, OPEN_CONTRACTS))) {
            throw new BusinessRuleException(VEHICLE_IN_USE,
                    "No se puede dar de baja: el vehículo está alquilado o tiene contratos abiertos.");
        }
        vehicle.setActive(active);
        auditService.record(AuditAction.STATUS_CHANGE, VEHICLE_ENTITY, id, values("active", !active),
                values("active", active));
        rentalCatalogCache.invalidateAfterCommit();
        vehicleRepository.flush();
        return toResponse(vehicle);
    }

    @Override
    @Transactional
    public VehicleResponse changeStatus(UUID id, VehicleStatusChangeRequest request) {
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        VehicleStatus target = request.status();
        if (!vehicle.isActive()) {
            throw new BusinessRuleException(VEHICLE_INACTIVE, "El vehículo está dado de baja.");
        }
        if (!MANUAL_STATUSES.contains(target) || !MANUAL_STATUSES.contains(vehicle.getStatus())) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION,
                    "El estado ALQUILADO solo se asigna o retira al entregar o recibir un vehículo de un contrato.");
        }
        if (target == vehicle.getStatus()) {
            throw new BusinessRuleException(INVALID_STATUS_TRANSITION, "El vehículo ya está en ese estado.");
        }
        if (target != VehicleStatus.DISPONIBLE
                && contractRepository.existsByVehicleIdAndStatusIn(id, EnumSet.of(ContractStatus.PENDIENTE))) {
            throw new BusinessRuleException(VEHICLE_HAS_PENDING_CONTRACT,
                    "El vehículo tiene una solicitud de alquiler pendiente. Resuélvela antes de cambiar su estado.");
        }
        vehicleStatusService.changeStatus(vehicle, target, request.reason(), currentUserProvider.currentUserId());
        vehicleRepository.flush();
        return toResponse(findVehicle(id));
    }

    // ------------------------------------------------------------------ imágenes

    @Override
    @Transactional(readOnly = true)
    public List<VehicleImageResponse> listImages(UUID vehicleId) {
        findVehicle(vehicleId);
        return images(vehicleId);
    }

    @Override
    @Transactional
    public List<VehicleImageResponse> uploadImage(UUID vehicleId, MultipartFile file) {
        Vehicle vehicle = findVehicle(vehicleId);
        long count = imageRepository.countByVehicleId(vehicleId);
        if (count >= MAX_IMAGES) {
            throw new BusinessRuleException(IMAGE_LIMIT_REACHED, "Cada vehículo admite hasta " + MAX_IMAGES + " imágenes.");
        }
        VehicleImage image = new VehicleImage();
        image.setVehicle(vehicle);
        image.setImageUrl(storageService.storeImage("vehicles/" + vehicleId, file));
        image.setPrimary(count == 0);
        image.setSortOrder((short) count);
        imageRepository.save(image);
        rentalCatalogCache.invalidateAfterCommit();
        return images(vehicleId);
    }

    @Override
    @Transactional
    public List<VehicleImageResponse> updateImage(UUID vehicleId, UUID imageId, VehicleImageUpdateRequest request) {
        VehicleImage image = findImage(vehicleId, imageId);
        if (Boolean.TRUE.equals(request.primary()) && !image.isPrimary()) {
            imageRepository.findByVehicleIdOrderBySortOrderAscCreatedAtAsc(vehicleId)
                    .forEach(other -> other.setPrimary(other.getId().equals(imageId)));
        }
        if (request.sortOrder() != null) {
            image.setSortOrder(request.sortOrder());
        }
        rentalCatalogCache.invalidateAfterCommit();
        return images(vehicleId);
    }

    @Override
    @Transactional
    public List<VehicleImageResponse> deleteImage(UUID vehicleId, UUID imageId) {
        VehicleImage image = findImage(vehicleId, imageId);
        boolean wasPrimary = image.isPrimary();
        String url = image.getImageUrl();
        imageRepository.delete(image);
        imageRepository.flush();
        if (wasPrimary) {
            imageRepository.findByVehicleIdOrderBySortOrderAscCreatedAtAsc(vehicleId).stream()
                    .findFirst()
                    .ifPresent(next -> next.setPrimary(true));
        }
        storageService.delete(url);
        rentalCatalogCache.invalidateAfterCommit();
        return images(vehicleId);
    }

    // ------------------------------------------------------------------ utilidades

    private void applyData(Vehicle vehicle, VehicleData data) {
        int maxYear = LocalDate.now(clock).getYear() + 1;
        if (data.manufactureYear() > maxYear) {
            throw new BusinessRuleException(INVALID_MANUFACTURE_YEAR, "El año de fabricación no puede ser mayor a " + maxYear + ".");
        }
        vehicle.setModel(modelRepository.findWithBrandById(data.modelId())
                .orElseThrow(() -> ResourceNotFoundException.of("Modelo", data.modelId())));
        vehicle.setCategory(categoryRepository.findById(data.categoryId())
                .orElseThrow(() -> ResourceNotFoundException.of("Categoría", data.categoryId())));
        vehicle.setVin(data.vin());
        vehicle.setManufactureYear(data.manufactureYear().shortValue());
        vehicle.setColor(data.color());
        vehicle.setDailyRate(data.dailyRate());
        vehicle.setGpsDeviceId(data.gpsDeviceId());
        vehicle.setInsurancePolicy(data.insurancePolicy());
        vehicle.setInsuranceExpiry(data.insuranceExpiry());
        vehicle.setTechnicalReviewExpiry(data.technicalReviewExpiry());
        vehicle.setSoatExpiry(data.soatExpiry());
    }

    private VehicleResponse toResponse(Vehicle vehicle) {
        return mapper.toResponse(vehicle, imageRepository.findByVehicleIdOrderBySortOrderAscCreatedAtAsc(vehicle.getId()));
    }

    private List<VehicleImageResponse> images(UUID vehicleId) {
        return imageRepository.findByVehicleIdOrderBySortOrderAscCreatedAtAsc(vehicleId).stream()
                .map(mapper::toResponse).toList();
    }

    private Map<UUID, String> primaryImageUrls(List<UUID> vehicleIds) {
        if (vehicleIds.isEmpty()) {
            return Map.of();
        }
        return imageRepository.findByVehicleIdInAndPrimaryTrue(vehicleIds).stream()
                .collect(Collectors.toMap(image -> image.getVehicle().getId(), VehicleImage::getImageUrl, (a, b) -> a));
    }

    private Vehicle findVehicle(UUID id) {
        return vehicleRepository.findWithCatalogById(id).orElseThrow(() -> notFound(id));
    }

    private VehicleImage findImage(UUID vehicleId, UUID imageId) {
        findVehicle(vehicleId);
        return imageRepository.findByIdAndVehicleId(imageId, vehicleId)
                .orElseThrow(() -> ResourceNotFoundException.of("Imagen", imageId));
    }

    private static ResourceNotFoundException notFound(UUID id) {
        return ResourceNotFoundException.of("Vehículo", id);
    }

    private static ConflictException gpsAlreadyAssigned() {
        return new ConflictException(GPS_DEVICE_ALREADY_ASSIGNED, "Ese dispositivo GPS ya está asignado a otro vehículo.");
    }

    private static Specification<Vehicle> toSpecification(VehicleFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.categoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }
            if (filter.brandId() != null) {
                predicates.add(cb.equal(root.get("model").get("brand").get("id"), filter.brandId()));
            }
            if (filter.active() != null) {
                predicates.add(cb.equal(root.get("active"), filter.active()));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String like = "%" + filter.q().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("plate")), like),
                        cb.like(cb.lower(root.get("model").get("name")), like),
                        cb.like(cb.lower(root.get("model").get("brand").get("name")), like)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
