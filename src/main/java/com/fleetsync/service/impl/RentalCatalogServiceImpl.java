package com.fleetsync.service.impl;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.RentalCatalogFilter;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogDetailResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogItemResponse;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleImage;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.VehicleMapper;
import com.fleetsync.repository.VehicleImageRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.service.RentalCatalogService;
import com.fleetsync.service.cache.RentalCatalogCache;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RentalCatalogServiceImpl implements RentalCatalogService {

    private final VehicleRepository vehicleRepository;
    private final VehicleImageRepository imageRepository;
    private final RentalCatalogCache cache;
    private final VehicleMapper mapper;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RentalCatalogItemResponse> list(RentalCatalogFilter filter, Pageable pageable) {
        Sort.Direction direction = pageable.getSort().getOrderFor("dailyRate") != null
                ? pageable.getSort().getOrderFor("dailyRate").getDirection()
                : Sort.Direction.ASC;
        Pageable safePageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(direction, "dailyRate").and(Sort.by("id")));
        LocalDate today = LocalDate.now(clock);
        String key = String.join("|", String.valueOf(filter.categoryId()), String.valueOf(filter.transmission()),
                String.valueOf(filter.minRate()), String.valueOf(filter.maxRate()), String.valueOf(today),
                String.valueOf(safePageable.getPageNumber()), String.valueOf(safePageable.getPageSize()), direction.name());

        return cache.getOrLoad(key, () -> {
            Page<Vehicle> page = vehicleRepository.findAll(rentable(today).and(byFilter(filter)), safePageable);
            Map<UUID, String> images = primaryImages(page.getContent());
            return PageResponse.from(page, vehicle -> mapper.toCatalogItem(vehicle, images.get(vehicle.getId())));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public RentalCatalogDetailResponse get(UUID vehicleId) {
        if (!isRentable(vehicleId)) {
            throw ResourceNotFoundException.of("Vehículo disponible", vehicleId);
        }
        Vehicle vehicle = vehicleRepository.findWithCatalogById(vehicleId).orElseThrow();
        List<VehicleImage> images = imageRepository.findByVehicleIdOrderBySortOrderAscCreatedAtAsc(vehicleId);
        return mapper.toCatalogDetail(vehicle, images);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isRentable(UUID vehicleId) {
        Specification<Vehicle> byId = (root, query, cb) -> cb.equal(root.get("id"), vehicleId);
        return vehicleRepository.count(rentable(LocalDate.now(clock)).and(byId)) > 0;
    }

    /** RN-03-07: activo, DISPONIBLE, sin solicitud PENDIENTE y SOAT/revisión técnica vigentes. */
    private static Specification<Vehicle> rentable(LocalDate today) {
        return (root, query, cb) -> {
            Subquery<UUID> pending = query.subquery(UUID.class);
            Root<Contract> contract = pending.from(Contract.class);
            pending.select(contract.get("id")).where(
                    cb.equal(contract.get("vehicle"), root),
                    cb.equal(contract.get("status"), ContractStatus.PENDIENTE));
            return cb.and(
                    cb.isTrue(root.get("active")),
                    cb.equal(root.get("status"), VehicleStatus.DISPONIBLE),
                    cb.not(cb.exists(pending)),
                    cb.or(cb.isNull(root.get("soatExpiry")), cb.greaterThanOrEqualTo(root.get("soatExpiry"), today)),
                    cb.or(cb.isNull(root.get("technicalReviewExpiry")),
                            cb.greaterThanOrEqualTo(root.get("technicalReviewExpiry"), today)));
        };
    }

    private static Specification<Vehicle> byFilter(RentalCatalogFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.categoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }
            if (filter.transmission() != null) {
                predicates.add(cb.equal(root.get("transmission"), filter.transmission()));
            }
            if (filter.minRate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dailyRate"), filter.minRate()));
            }
            if (filter.maxRate() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dailyRate"), filter.maxRate()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<UUID, String> primaryImages(List<Vehicle> vehicles) {
        if (vehicles.isEmpty()) {
            return Map.of();
        }
        return imageRepository.findByVehicleIdInAndPrimaryTrue(vehicles.stream().map(Vehicle::getId).toList()).stream()
                .collect(Collectors.toMap(image -> image.getVehicle().getId(), VehicleImage::getImageUrl, (a, b) -> a));
    }
}
