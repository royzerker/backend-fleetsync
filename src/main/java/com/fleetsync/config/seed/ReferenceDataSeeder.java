package com.fleetsync.config.seed;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.entity.MetricDefinition;
import com.fleetsync.entity.SlaMetric;
import com.fleetsync.entity.VehicleBrand;
import com.fleetsync.entity.VehicleCategory;
import com.fleetsync.entity.VehicleModel;
import com.fleetsync.entity.enums.ComparisonOperator;
import com.fleetsync.repository.MetricDefinitionRepository;
import com.fleetsync.repository.SlaMetricRepository;
import com.fleetsync.repository.VehicleBrandRepository;
import com.fleetsync.repository.VehicleCategoryRepository;
import com.fleetsync.repository.VehicleModelRepository;

import lombok.RequiredArgsConstructor;

/**
 * Catálogos obligatorios (todos los perfiles): categorías, marcas y modelos de
 * vehículo, métricas de SLA y definiciones de KPI. Solo inserta lo que falta.
 */
@Component
@RequiredArgsConstructor
public class ReferenceDataSeeder {

    private final VehicleCategoryRepository categoryRepository;
    private final VehicleBrandRepository brandRepository;
    private final VehicleModelRepository modelRepository;
    private final SlaMetricRepository slaMetricRepository;
    private final MetricDefinitionRepository metricDefinitionRepository;

    @Transactional
    public void seed() {
        seedCategories();
        seedBrandsAndModels();
        seedSlaMetrics();
        seedMetricDefinitions();
    }

    private void seedCategories() {
        category("HATCHBACK", "Hatchback", "Compacto urbano");
        category("SEDAN", "Sedán", "Auto de 4 puertas con maletera");
        category("SUV", "SUV", "Vehículo utilitario deportivo");
        category("PICKUP", "Pickup", "Camioneta con tolva");
        category("VAN", "Van", "Transporte de pasajeros o carga");
    }

    private void seedBrandsAndModels() {
        Map<String, List<String>> catalog = new LinkedHashMap<>();
        catalog.put("Toyota", List.of("Corolla", "Yaris", "Hilux"));
        catalog.put("Hyundai", List.of("Tucson", "Accent"));
        catalog.put("Kia", List.of("Rio", "Sportage"));
        catalog.put("Nissan", List.of("Versa", "Frontier"));

        catalog.forEach((brandName, models) -> {
            VehicleBrand brand = brandRepository.findByNameIgnoreCase(brandName).orElseGet(() -> {
                VehicleBrand created = new VehicleBrand();
                created.setName(brandName);
                return brandRepository.save(created);
            });
            models.forEach(modelName -> {
                if (modelRepository.findByBrandAndNameIgnoreCase(brand, modelName).isEmpty()) {
                    VehicleModel model = new VehicleModel();
                    model.setBrand(brand);
                    model.setName(modelName);
                    modelRepository.save(model);
                }
            });
        });
    }

    private void seedSlaMetrics() {
        slaMetric("DISPONIBILIDAD", "Disponibilidad del vehículo",
                "% del periodo en que el vehículo estuvo operativo", "%", ComparisonOperator.GTE);
        slaMetric("TIEMPO_REEMPLAZO", "Tiempo de reemplazo",
                "Horas para entregar un vehículo sustituto ante falla", "horas", ComparisonOperator.LTE);
        slaMetric("TIEMPO_RESPUESTA", "Tiempo de respuesta",
                "Horas para atender una incidencia reportada", "horas", ComparisonOperator.LTE);
        slaMetric("MANTENIMIENTO_A_TIEMPO", "Mantenimientos a tiempo",
                "% de mantenimientos ejecutados en la fecha programada", "%", ComparisonOperator.GTE);
    }

    private void seedMetricDefinitions() {
        metric("OCUPACION_FLOTA", "Tasa de ocupación de flota", "Vehículos alquilados / vehículos activos", "%");
        metric("INGRESOS_PERIODO", "Ingresos del periodo", "Pagos registrados en el periodo", "PEN");
        metric("TASA_MOROSIDAD", "Tasa de morosidad", "Saldo vencido / total facturado", "%");
        metric("CLIENTES_MOROSOS", "Clientes morosos", "Clientes con al menos una factura vencida", "clientes");
        metric("CUMPLIMIENTO_SLA", "Cumplimiento de SLA", "Mediciones conformes / total de mediciones", "%");
        metric("CONTRATOS_ACTIVOS", "Contratos activos", "Contratos en estado ACTIVO", "contratos");
    }

    private void category(String code, String name, String description) {
        if (categoryRepository.findByCode(code).isEmpty()) {
            VehicleCategory category = new VehicleCategory();
            category.setCode(code);
            category.setName(name);
            category.setDescription(description);
            categoryRepository.save(category);
        }
    }

    private void slaMetric(String code, String name, String description, String unit, ComparisonOperator operator) {
        if (slaMetricRepository.findByCode(code).isEmpty()) {
            SlaMetric metric = new SlaMetric();
            metric.setCode(code);
            metric.setName(name);
            metric.setDescription(description);
            metric.setUnit(unit);
            metric.setComparisonOperator(operator);
            slaMetricRepository.save(metric);
        }
    }

    private void metric(String code, String name, String description, String unit) {
        if (metricDefinitionRepository.findByCode(code).isEmpty()) {
            MetricDefinition definition = new MetricDefinition();
            definition.setCode(code);
            definition.setName(name);
            definition.setDescription(description);
            definition.setUnit(unit);
            metricDefinitionRepository.save(definition);
        }
    }
}
