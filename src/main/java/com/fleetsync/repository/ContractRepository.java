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

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;

public interface ContractRepository extends JpaRepository<Contract, UUID>, JpaSpecificationExecutor<Contract> {

    Optional<Contract> findByContractNumber(String contractNumber);

    boolean existsByVehicleIdAndStatusIn(UUID vehicleId, Collection<ContractStatus> statuses);

    boolean existsByClientIdAndStatusIn(UUID clientId, Collection<ContractStatus> statuses);

    @EntityGraph(attributePaths = { "vehicle", "vehicle.model", "vehicle.model.brand" })
    List<Contract> findByClientIdOrderByStartDateDesc(UUID clientId);

    /** Contrato en curso de cada vehículo para el popup del mapa (PRD-04 HU-04-03). */
    @EntityGraph(attributePaths = "client")
    List<Contract> findByVehicleIdInAndStatusIn(Collection<UUID> vehicleIds, Collection<ContractStatus> statuses);

    @EntityGraph(attributePaths = { "client", "vehicle", "vehicle.model", "vehicle.model.brand", "createdBy", "approvedBy" })
    Optional<Contract> findWithDetailsById(UUID id);

    @Override
    @EntityGraph(attributePaths = { "client", "vehicle", "vehicle.model", "vehicle.model.brand" })
    Page<Contract> findAll(Specification<Contract> spec, Pageable pageable);

    // ------------------------------------------------------------------ jobs (PRD-06 HU-06-12, PRD-08 HU-08-02)

    @Query("select c.id from Contract c where c.status = :status and c.endDate < :date")
    List<UUID> findIdsByStatusAndEndDateBefore(ContractStatus status, LocalDate date);

    @Query("select c.id from Contract c where c.status = :status and c.startDate < :date")
    List<UUID> findIdsByStatusAndStartDateBefore(ContractStatus status, LocalDate date);

    @Query("select c.id from Contract c where c.status = :status and c.endDate between :from and :to")
    List<UUID> findIdsByStatusAndEndDateBetween(ContractStatus status, LocalDate from, LocalDate to);

    @Query("select c.id from Contract c where c.status = :status and c.billingFrequency <> :frequency")
    List<UUID> findIdsByStatusAndBillingFrequencyNot(ContractStatus status, BillingFrequency frequency);

    /** Contrato del vehículo que cubre una fecha (advertencia al programar mantenimiento, PRD-05 HU-05-01). */
    Optional<Contract> findFirstByVehicleIdAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(UUID vehicleId,
            Collection<ContractStatus> statuses, LocalDate date, LocalDate sameDate);

    /** Contratos abiertos del cliente (alerta de licencia por vencer, PRD-09). */
    @Query("select c.id from Contract c where c.status in :statuses and c.client.driverLicenseExpiry is not null"
            + " and c.client.driverLicenseExpiry <= :limit")
    List<UUID> findIdsWithClientLicenseExpiringBy(Collection<ContractStatus> statuses, LocalDate limit);

    long countByStatus(ContractStatus status);

    long countByStatusAndEndDateBetween(ContractStatus status, LocalDate from, LocalDate to);

    /** Solicitudes por revisar: PENDIENTE sin aprobación (RN-06-12). */
    long countByStatusAndApprovedAtIsNull(ContractStatus status);
}
