package com.fleetsync.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import com.fleetsync.entity.enums.PeriodType;

/** Snapshots históricos de los KPIs del catálogo (PRD-10 HU-10-03). */
public interface KpiSnapshotService {

    String OCUPACION_FLOTA = "OCUPACION_FLOTA";
    String INGRESOS_PERIODO = "INGRESOS_PERIODO";
    String TASA_MOROSIDAD = "TASA_MOROSIDAD";
    String CLIENTES_MOROSOS = "CLIENTES_MOROSOS";
    String CUMPLIMIENTO_SLA = "CUMPLIMIENTO_SLA";
    String CONTRATOS_ACTIVOS = "CONTRATOS_ACTIVOS";

    /**
     * Guarda el snapshot DIARIO de {@code day} de cada KPI que aún no lo tenga
     * (idempotente por {@code uq_metric_snapshot_period}).
     *
     * @return snapshots creados
     */
    int snapshotDay(LocalDate day);

    /**
     * Agrega los DIARIO de [{@code start}, {@code end}] en un snapshot SEMANAL, MENSUAL o
     * ANUAL: promedio para porcentajes y conteos, suma para ingresos.
     */
    int aggregate(PeriodType type, LocalDate start, LocalDate end);

    /** Guarda valores ya calculados (seed sintético de demo); omite los que existen. */
    int saveIfAbsent(PeriodType type, LocalDate start, LocalDate end, Map<String, BigDecimal> values);
}
