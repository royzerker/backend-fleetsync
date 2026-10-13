package com.fleetsync.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.MaintenanceRecord;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.MaintenanceStatus;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, UUID>,
        JpaSpecificationExecutor<MaintenanceRecord> {

    boolean existsByVehicleAndScheduledDate(Vehicle vehicle, LocalDate scheduledDate);

    @EntityGraph(attributePaths = { "vehicle", "vehicle.model", "vehicle.model.brand", "createdBy" })
    Optional<MaintenanceRecord> findWithDetailsById(UUID id);

    @Override
    @EntityGraph(attributePaths = { "vehicle", "vehicle.model", "vehicle.model.brand", "createdBy" })
    Page<MaintenanceRecord> findAll(Specification<MaintenanceRecord> spec, Pageable pageable);

    @EntityGraph(attributePaths = { "vehicle", "vehicle.model", "vehicle.model.brand", "createdBy" })
    List<MaintenanceRecord> findByVehicleIdOrderByScheduledDateDesc(UUID vehicleId);

    /** Otros mantenimientos EN_PROCESO del vehículo (HU-05-03: si los hay, sigue en MANTENIMIENTO). */
    boolean existsByVehicleIdAndStatusAndIdNot(UUID vehicleId, MaintenanceStatus status, UUID excludedId);

    @Query("select m.id from MaintenanceRecord m where m.status in :statuses and m.scheduledDate between :from and :to")
    List<UUID> findIdsByStatusInAndScheduledDateBetween(Collection<MaintenanceStatus> statuses, LocalDate from, LocalDate to);

    /** Mantenimientos no cancelados programados en un periodo (PRD-07 MANTENIMIENTO_A_TIEMPO). */
    List<MaintenanceRecord> findByVehicleIdAndStatusNotAndScheduledDateBetween(UUID vehicleId, MaintenanceStatus status,
            LocalDate from, LocalDate to);

    long countByStatus(MaintenanceStatus status);

    long countByStatusAndScheduledDateBetween(MaintenanceStatus status, LocalDate from, LocalDate to);
}
