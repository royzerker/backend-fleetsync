package com.fleetsync.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import com.fleetsync.entity.enums.PeriodType;

public interface KpiSnapshotService {
    String OCUPACION_FLOTA = "OCUPACION_FLOTA";
    String INGRESOS_PERIODO = "INGRESOS_PERIODO";
    String TASA_MOROSIDAD = "TASA_MOROSIDAD";
    String CLIENTES_MOROSOS = "CLIENTES_MOROSOS";
    String CUMPLIMIENTO_SLA = "CUMPLIMIENTO_SLA";
    String CONTRATOS_ACTIVOS = "CONTRATOS_ACTIVOS";

    int snapshotDay(LocalDate day);

    int aggregate(PeriodType type, LocalDate start, LocalDate end);

    int saveIfAbsent(PeriodType type, LocalDate start, LocalDate end, Map<String, BigDecimal> values);
}
