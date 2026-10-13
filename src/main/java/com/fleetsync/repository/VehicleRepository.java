package com.fleetsync.repository;

import com.fleetsync.repository.projection.KpiProjections.StatusCount;
import com.fleetsync.repository.projection.KpiProjections.CategoryOccupancy;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.VehicleStatus;

import jakarta.persistence.LockModeType;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID>, JpaSpecificationExecutor<Vehicle> {

    Optional<Vehicle> findByPlate(String plate);

    boolean existsByPlate(String plate);

    boolean existsByVinAndIdNot(String vin, UUID id);

    boolean existsByVin(String vin);

    boolean existsByGpsDeviceIdAndIdNot(String gpsDeviceId, UUID id);

    boolean existsByGpsDeviceId(String gpsDeviceId);

    long countByModelId(UUID modelId);

    long countByCategoryId(UUID categoryId);

    @EntityGraph(attributePaths = { "model", "model.brand", "category" })
    Optional<Vehicle> findWithCatalogById(UUID id);

    /** Bloquea la fila del vehículo (contratos, PRD-06 RN-06-03, y cambios de estado). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    Optional<Vehicle> findByIdForUpdate(UUID id);

    @Override
    @EntityGraph(attributePaths = { "model", "model.brand", "category" })
    Page<Vehicle> findAll(Specification<Vehicle> spec, Pageable pageable);

    @EntityGraph(attributePaths = { "model", "model.brand", "category" })
    List<Vehicle> findAll(Specification<Vehicle> spec, Sort sort);

    /** Dispositivo registrado en un vehículo activo (PRD-04 HU-04-01). */
    Optional<Vehicle> findByGpsDeviceIdAndActiveTrue(String gpsDeviceId);

    List<Vehicle> findByStatusAndActiveTrue(VehicleStatus status);

    /**
     * Última posición (HU-04-02) con un UPDATE directo: no incrementa {@code version}
     * (la telemetría no debe chocar con las ediciones del personal) y descarta en la
     * misma sentencia las lecturas más antiguas que la última registrada.
     *
     * @return 1 si la lectura movió el vehículo; 0 si era atrasada
     */
    @Modifying
    @Query("""
            update Vehicle v set v.currentLatitude = :latitude, v.currentLongitude = :longitude,
                v.lastLocationAt = :recordedAt,
                v.mileageKm = case when :odometerKm is not null and :odometerKm > v.mileageKm
                    then :odometerKm else v.mileageKm end
            where v.id = :id and (v.lastLocationAt is null or v.lastLocationAt < :recordedAt)
            """)
    int updateLastPosition(UUID id, BigDecimal latitude, BigDecimal longitude, Instant recordedAt, Integer odometerKm);

    /** Vehículos activos por estado (PRD-10, reemplaza {@code v_fleet_occupancy}). */
    @Query("select new com.fleetsync.repository.projection.KpiProjections$StatusCount(v.status, count(v))"
            + " from Vehicle v where v.active = true group by v.status")
    List<StatusCount> countActiveByStatus();

    @Query("select new com.fleetsync.repository.projection.KpiProjections$CategoryOccupancy(c.name, count(v),"
            + " sum(case when v.status = com.fleetsync.entity.enums.VehicleStatus.ALQUILADO then 1 else 0 end))"
            + " from Vehicle v join v.category c where v.active = true group by c.name order by c.name")
    List<CategoryOccupancy> occupancyByCategory();
}
