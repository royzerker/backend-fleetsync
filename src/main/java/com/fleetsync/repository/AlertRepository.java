package com.fleetsync.repository;

import com.fleetsync.entity.enums.AlertStatus;
import java.util.List;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.fleetsync.entity.Alert;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.enums.AlertType;

public interface AlertRepository extends JpaRepository<Alert, UUID>, JpaSpecificationExecutor<Alert> {

    boolean existsByAlertTypeAndInvoiceAndTriggerDate(AlertType alertType, Invoice invoice, LocalDate triggerDate);

    @Override
    @EntityGraph(attributePaths = "resolvedBy")
    Page<Alert> findAll(Specification<Alert> spec, Pageable pageable);

    /** "Alertas recientes" del dashboard (PRD-10 HU-10-01). */
    List<Alert> findTop5ByStatusOrderByCreatedAtDesc(AlertStatus status);
}
