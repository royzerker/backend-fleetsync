package com.fleetsync.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.entity.MetricDefinition;
import com.fleetsync.entity.MetricSnapshot;
import com.fleetsync.entity.enums.PeriodType;
import com.fleetsync.repository.MetricDefinitionRepository;
import com.fleetsync.repository.MetricSnapshotRepository;
import com.fleetsync.service.KpiSnapshotService;
import com.fleetsync.service.kpi.KpiCalculator;
import com.fleetsync.service.kpi.KpiCalculator.Delinquency;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class KpiSnapshotServiceImpl implements KpiSnapshotService {

    /** CUMPLIMIENTO_SLA se mide sobre los últimos 30 días; sin mediciones se registra 100 %. */
    private static final int SLA_WINDOW_DAYS = 30;
    private static final BigDecimal HUNDRED = new BigDecimal("100.00");

    private final MetricDefinitionRepository definitionRepository;
    private final MetricSnapshotRepository snapshotRepository;
    private final KpiCalculator calculator;

    @Override
    @Transactional
    public int snapshotDay(LocalDate day) {
        Delinquency delinquency = calculator.delinquency();
        BigDecimal sla = calculator.slaCompliance(day.minusDays(SLA_WINDOW_DAYS - 1L), day);
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        // Ocupación, morosidad y contratos: estado al momento del job (RN-10-03).
        values.put(OCUPACION_FLOTA, calculator.fleet().occupancyPct());
        values.put(INGRESOS_PERIODO, calculator.revenue(day, day));
        values.put(TASA_MOROSIDAD, delinquency.ratePct());
        values.put(CLIENTES_MOROSOS, BigDecimal.valueOf(delinquency.clients()));
        values.put(CUMPLIMIENTO_SLA, sla != null ? sla : HUNDRED);
        values.put(CONTRATOS_ACTIVOS, BigDecimal.valueOf(calculator.activeContracts()));
        return saveIfAbsent(PeriodType.DIARIO, day, day, values);
    }

    @Override
    @Transactional
    public int aggregate(PeriodType type, LocalDate start, LocalDate end) {
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        for (MetricDefinition definition : definitionRepository.findAll()) {
            List<BigDecimal> daily = snapshotRepository.findByMetricDefinitionIdAndPeriodTypeAndPeriodStartBetween(
                    definition.getId(), PeriodType.DIARIO, start, end).stream().map(MetricSnapshot::getMetricValue).toList();
            if (daily.isEmpty()) {
                continue;
            }
            BigDecimal sum = daily.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            values.put(definition.getCode(), "PEN".equals(definition.getUnit()) ? sum
                    : sum.divide(BigDecimal.valueOf(daily.size()), 4, RoundingMode.HALF_UP));
        }
        return saveIfAbsent(type, start, end, values);
    }

    @Override
    @Transactional
    public int saveIfAbsent(PeriodType type, LocalDate start, LocalDate end, Map<String, BigDecimal> values) {
        int created = 0;
        for (MetricDefinition definition : definitionRepository.findAll()) {
            BigDecimal value = values.get(definition.getCode());
            if (value == null || snapshotRepository.existsByMetricDefinitionIdAndPeriodTypeAndPeriodStart(definition.getId(),
                    type, start)) {
                continue;
            }
            MetricSnapshot snapshot = new MetricSnapshot();
            snapshot.setMetricDefinition(definition);
            snapshot.setPeriodType(type);
            snapshot.setPeriodStart(start);
            snapshot.setPeriodEnd(end);
            snapshot.setMetricValue(value.setScale(4, RoundingMode.HALF_UP));
            snapshotRepository.save(snapshot);
            created++;
        }
        return created;
    }
}
