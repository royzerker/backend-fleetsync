# PRD-10 — Dashboard de KPIs y reportes

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Must |
| Depende de | PRD-03, PRD-06, PRD-08 (y PRD-07, PRD-09 para widgets) |
| Tablas | `metric_definition`, `metric_snapshot` + consultas agregadas sobre `vehicle`, `contract`, `invoice`, `payment`, `maintenance_record`, `sla_compliance_record` |
| Mockups | Fig. 13 Inicio admin; módulo Reportes en Fig. 4 (Tasa de ocupación, Ingresos por periodo, Clientes morosos) |

## 1. Resumen y problema
La gerencia no tiene indicadores confiables (ocupación, ingresos, morosidad) porque la información está repartida entre WhatsApp, Excel y papel. Este módulo ofrece un dashboard en vivo con los KPIs estratégicos y tres reportes clave con su evolución histórica, que es el objetivo general del proyecto: "métricas claras en tiempo real para la toma de decisiones".

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Dashboard rápido | p95 de `GET /dashboard` < 800 ms (con caché Redis) |
| Datos frescos | KPIs reflejan un pago o un cambio de estado en < 5 s (evento WS + recarga) |
| Histórico | Snapshot diario de los 6 KPIs del catálogo, sin huecos |

## 3. Alcance
**Incluye**: dashboard del personal, KPIs en vivo, widget de alertas recientes, snapshots diarios/semanales/mensuales, reportes de ocupación, ingresos y morosidad, exportación CSV.
**Fuera de alcance**: constructor de reportes a medida, exportación PDF/Excel, KPIs definidos por el usuario desde la UI (el catálogo crece por seed).

## 4. Actores y permisos
| Actor | Permisos |
|---|---|
| ADMINISTRADOR | `dashboard.read`, `report.read`, `report.export` |
| OPERADOR | `dashboard.read`, `report.read` |
| FINANZAS | `dashboard.read`, `report.read`, `report.export` |
| CLIENTE | Su propio inicio (PRD-06 HU-06-10), no este módulo |

## 5. Historias de usuario

### HU-10-01 Dashboard del personal (Fig. 13)
Tarjetas (valor actual + variación vs. periodo anterior cuando aplique):
| Tarjeta | Cálculo |
|---|---|
| Flota total | Vehículos con `is_active = true` (desglose por estado en tooltip) |
| Tasa de ocupación | `ALQUILADO` / activos × 100 (reemplaza `v_fleet_occupancy`) |
| Ingresos del mes | Σ pagos `REGISTRADO` con `payment_date` en el mes actual (vs. mes anterior a la misma fecha) |
| Contratos por vencer | `ACTIVO` con `end_date` entre hoy y hoy + `CONTRACT_EXPIRY_ALERT_DAYS` |
| Mantenimientos | `EN_PROCESO` + `PROGRAMADO` con `scheduled_date` en los próximos 7 días |
| Clientes morosos | Clientes con estado de pago `MOROSO` (RN-02-03) |

Además: "Alertas recientes" (5 últimas `ABIERTA`, de PRD-09), "Solicitudes pendientes" (contador, enlace a PRD-06) y mini-gráfico de ingresos de los últimos 6 meses.
- Cada tarjeta enlaza a su listado filtrado (ej. "Clientes morosos" → `/clientes?paymentStatus=MOROSO`).
- Las tarjetas se muestran según permisos del usuario (ej. FINANZAS no ve "Mantenimientos" si no tiene `maintenance.read`).

### HU-10-02 Dashboard en vivo
- El frontend se suscribe a `/topic/dashboard.kpis`. Cuando el backend publica `KPIS_CHANGED` (tras un pago, anulación, cambio de estado de contrato o vehículo), el frontend vuelve a pedir `GET /dashboard` (con debounce de 2 s).
- El backend invalida la caché Redis `fleetsync:kpi:*` en esos mismos eventos.

### HU-10-03 Snapshots de KPIs (job)
`KpiSnapshotJob` diario 01:30 guarda en `metric_snapshot` (`period_type = DIARIO`, periodo = ayer) los KPIs del catálogo:
| `code` | Valor |
|---|---|
| `OCUPACION_FLOTA` | Ocupación al momento del job (%) |
| `INGRESOS_PERIODO` | Σ pagos registrados de ayer (PEN) |
| `TASA_MOROSIDAD` | Saldo vencido / total facturado no anulado × 100 (%) |
| `CLIENTES_MOROSOS` | N° de clientes morosos |
| `CUMPLIMIENTO_SLA` | Mediciones conformes / total de mediciones del periodo × 100 (%) |
| `CONTRATOS_ACTIVOS` | Contratos `ACTIVO` |
- Al cerrar semana (lunes) y mes (día 1) guarda también `SEMANAL` y `MENSUAL` (promedio para porcentajes y conteos; suma para ingresos).
- Idempotente por `uq_metric_snapshot_period`. Si un día falta, el job puede recalcular un rango (`POST /admin/jobs/KpiSnapshotJob/run?from=&to=` en dev).
- Seed `dev`: generar 90 días de snapshots sintéticos coherentes para que los gráficos tengan datos en la demo.

### HU-10-04 Reporte de tasa de ocupación
- Serie temporal (diaria, semanal o mensual) desde `metric_snapshot` en un rango elegido; ocupación actual por categoría de vehículo; promedio, máximo y mínimo del rango.

### HU-10-05 Reporte de ingresos por periodo
- Ingresos cobrados agrupados por día, semana o mes (reemplaza `v_revenue_by_month`), desglose por método de pago y por categoría de vehículo; facturado vs. cobrado en el mismo periodo.

### HU-10-06 Reporte de clientes morosos
- Lista de clientes `MOROSO` con saldo vencido, N° de facturas vencidas, días máximos de atraso y tramos de antigüedad (1–30, 31–60, 61–90, > 90 días). Totales por tramo. Enlace a la ficha del cliente.

### HU-10-07 Exportar CSV
- Cada reporte puede exportarse a CSV (UTF-8 con BOM, separador `;` para Excel en español) con los filtros aplicados. Requiere `report.export`.

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-10-01 | Todos los cálculos usan las mismas consultas/proyecciones que los módulos origen (un único lugar para "saldo", "moroso", "ocupación"). |
| RN-10-02 | Fechas y meses se calculan en `America/Lima`. |
| RN-10-03 | Los reportes históricos leen `metric_snapshot`; el dashboard y "estado actual" calculan en vivo. |
| RN-10-04 | Rango máximo de un reporte: 2 años; agrupación diaria máxima: 92 días. |

## 7. Modelo de datos
`metric_definition(id UUID, code, name, description, unit)` — seed con los 6 códigos de HU-10-03.
`metric_snapshot(id UUID, metric_definition_id, period_type, period_start, period_end, metric_value DECIMAL(14,4), calculated_at)` — enum `PeriodType { DIARIO, SEMANAL, MENSUAL, ANUAL }`.

## 8. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/dashboard` | `dashboard.read` | HU-10-01 (tarjetas según permisos) |
| `GET /api/v1/reports/occupancy?from=&to=&groupBy=` | `report.read` | HU-10-04 |
| `GET /api/v1/reports/revenue?from=&to=&groupBy=` | `report.read` | HU-10-05 |
| `GET /api/v1/reports/delinquent-clients` | `report.read` | HU-10-06 |
| `GET /api/v1/reports/{report}/export?…` | `report.export` | HU-10-07 (`text/csv`) |
| `GET /api/v1/metrics/{code}/snapshots?periodType=&from=&to=` | `report.read` | Serie de un KPI |

Ejemplo `GET /dashboard`:
```json
{
  "fleetTotal": 48, "fleetByStatus": { "DISPONIBLE": 9, "ALQUILADO": 36, "MANTENIMIENTO": 3, "FUERA_DE_SERVICIO": 0 },
  "occupancyRatePct": 75.00,
  "revenueThisMonth": 58400.00, "revenuePreviousMonthToDate": 51200.00,
  "contractsExpiringSoon": 5, "maintenanceUpcoming": 3, "delinquentClients": 4,
  "pendingRequests": 2,
  "recentAlerts": [ { "id": "…", "type": "CONTRATO_POR_VENCER", "reference": "CTR-2026-001042", "triggerDate": "2026-09-25" } ],
  "revenueLast6Months": [ { "period": "2026-05", "amount": 48200.00 } ],
  "generatedAt": "2026-10-08T15:00:00Z"
}
```

## 9. Frontend
| Pantalla | Ruta |
|---|---|
| Dashboard (Fig. 13) | `/dashboard` |
| Reportes | `/reportes/ocupacion`, `/reportes/ingresos`, `/reportes/morosos` |

- Gráficos con una librería ligera (ej. ngx-charts o Chart.js); seguir el skill `dataviz` para colores y formato.
- Selector de rango con atajos (Este mes, Últimos 3 meses, Este año) y botón "Exportar CSV" visible solo con `report.export`.

## 10. Requisitos no funcionales
- Caché Redis de 5 min por KPI, invalidada por eventos (HU-10-02).
- Las consultas agregadas deben usar los índices existentes (`idx_payment_date`, `idx_invoice_status_due`, `idx_vehicle_status`, `idx_contract_status_end`).

## 11. Casos de prueba mínimos
1. Con el seed (5 vehículos activos: 3 `ALQUILADO`, 1 `DISPONIBLE`, 1 `MANTENIMIENTO`) la ocupación = 60.00 %.
2. Registrar un pago invalida la caché y publica `KPIS_CHANGED`.
3. Ejecutar `KpiSnapshotJob` dos veces el mismo día → 6 snapshots, no 12.
4. Ingresos del mes excluyen pagos `ANULADO`.
5. OPERADOR `GET /reports/revenue/export` → 403.

## 12. Decisiones abiertas
- Confirmar con el negocio los nombres finales de los KPIs (pendiente del informe, sección 11).
