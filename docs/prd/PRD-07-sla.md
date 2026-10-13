# PRD-07 — Acuerdos de nivel de servicio (SLA)

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Should |
| Depende de | PRD-06 (y alimenta PRD-08, PRD-09, PRD-10) |
| Tablas | `sla_metric`, `contract_sla`, `sla_compliance_record` |
| Mockups | Modal contrato (Fig. 12, fila "SLA"); "Cumplimiento de SLA" en el flujo de navegación (Fig. 4) |

## 1. Resumen y problema
La empresa promete a sus clientes niveles de servicio (disponibilidad del vehículo, tiempo de reemplazo ante fallas) pero no puede medirlos porque la información está dispersa. Este módulo define los SLA de cada contrato, los mide periódicamente, detecta incumplimientos y aplica la penalidad pactada como descuento en la facturación.

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Medición objetiva | 100 % de SLA automáticos medidos al cierre de cada periodo |
| Reacción ante incumplimientos | Alerta `SLA_INCUMPLIDO` generada el mismo día de la medición |
| KPI de negocio | "Cumplimiento de SLA" (mediciones conformes / total) visible en el dashboard |

## 3. Alcance
**Incluye**: catálogo de métricas (seed), definición de SLA por contrato, medición automática de métricas calculables, registro manual de métricas no calculables, evaluación de cumplimiento, descuento por penalidad en la siguiente factura, consulta de cumplimiento.
**Fuera de alcance**: gestión de incidencias/tickets (de donde saldrían los tiempos de respuesta automáticos), plantillas de SLA por categoría de vehículo.

## 4. Actores y permisos
| Actor | Permisos |
|---|---|
| OPERADOR, ADMINISTRADOR | `sla.read`, `sla.manage` |
| FINANZAS | `sla.read` |
| CLIENTE | Ve el resumen de SLA dentro de su contrato (`contract.read`) |

## 5. Historias de usuario

### HU-07-01 Catálogo de métricas
- Seed del `DataSeeder`: `DISPONIBILIDAD` (%, ≥), `TIEMPO_REEMPLAZO` (horas, ≤), `TIEMPO_RESPUESTA` (horas, ≤), `MANTENIMIENTO_A_TIEMPO` (%, ≥). Solo lectura en la API (se amplía por seed).

### HU-07-02 Definir SLA de un contrato
- En contratos `PENDIENTE` o `ACTIVO`: agregar una o más métricas con umbral, periodo (`DIARIO`, `SEMANAL`, `MENSUAL`, `CONTRATO`) y % de penalidad (0–100).
- Una métrica una sola vez por contrato (`uq_contract_sla_metric`) → 409.
- Desactivar un SLA (`is_active = false`) deja de medirlo; no se borra si ya tiene mediciones.

### HU-07-03 Medición automática (job)
Diario 01:00. Para cada `contract_sla` activo de contratos `ACTIVO`, `VENCIDO` o recién `COMPLETADO`/`CANCELADO` cuyo periodo haya cerrado ayer (o el contrato terminó):
- **DISPONIBILIDAD** = horas del periodo en que el vehículo **no** estuvo en `MANTENIMIENTO` ni `FUERA_DE_SERVICIO` (según `vehicle_status_history`) / horas totales del periodo dentro del contrato × 100.
- **MANTENIMIENTO_A_TIEMPO** = mantenimientos del vehículo con `scheduled_date` en el periodo y `started_at` ≤ `scheduled_date` / mantenimientos con `scheduled_date` en el periodo × 100. Sin mantenimientos en el periodo → 100.
- Crea `sla_compliance_record` con `measured_value` e `is_compliant` (RN-07-02). Idempotente por (`contract_sla_id`, `period_start`, `period_end`).

### HU-07-04 Medición manual
- Para `TIEMPO_REEMPLAZO` y `TIEMPO_RESPUESTA` (sin fuente automática), el operador registra el valor medido del periodo con notas. Mismas reglas de unicidad y evaluación.

### HU-07-05 Incumplimiento
- Si `is_compliant = false`: alerta `SLA_INCUMPLIDO` (severidad ALTA) referenciando `sla_compliance_record_id`.
- Si `penalty_pct > 0`: la siguiente factura periódica (o la de cierre) del contrato incluye una línea `DESCUENTO` = −(`penalty_pct` % del monto de alquiler del periodo medido) (ver PRD-08 RN-08-09). Si no quedan facturas por emitir, se registra la penalidad pendiente en la alerta para que Finanzas la gestione.

### HU-07-06 Consultar cumplimiento
- En el detalle del contrato: tabla de SLA con umbral, última medición, estado (✔ cumple / ✖ incumple) e historial de mediciones.
- Vista global `/sla`: mediciones del mes con filtros por cumplimiento, métrica y cliente.

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-07-01 | Periodos: `DIARIO` (cada día), `SEMANAL` (lunes–domingo), `MENSUAL` (mes calendario), `CONTRATO` (todo el contrato, se mide al cerrar). Siempre recortados al rango real del contrato (entrega → devolución). |
| RN-07-02 | `is_compliant` = `measured_value <operador> threshold_value` usando `sla_metric.comparison_operator`. Se calcula en el service, nunca se recibe del cliente. |
| RN-07-03 | Umbral: para `%` entre 0 y 100; para `horas`/`minutos` > 0. |
| RN-07-04 | Una medición no se edita; si hubo un error se registra otra con notas (solo ADMINISTRADOR puede eliminar una medición manual, auditado). |
| RN-07-05 | Un descuento por SLA se aplica una sola vez por medición incumplida. |

## 7. Modelo de datos
`sla_metric(id UUID, code, name, description, unit, comparison_operator)` — enum `ComparisonOperator { GTE(">="), LTE("<="), GT(">"), LT("<"), EQ("=") }`.
`contract_sla(id UUID, contract_id, sla_metric_id, threshold_value, measurement_period, penalty_pct, is_active, created_at)` — enum `MeasurementPeriod { DIARIO, SEMANAL, MENSUAL, CONTRATO }`.
`sla_compliance_record(id UUID, contract_sla_id, period_start, period_end, measured_value, is_compliant, notes, measured_at)`.

## 8. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/sla-metrics` | `sla.read` | Catálogo |
| `GET /api/v1/contracts/{id}/slas` | `sla.read` o `contract.read` (propio) | SLA del contrato con última medición |
| `POST /api/v1/contracts/{id}/slas` | `sla.manage` | HU-07-02 |
| `PUT /api/v1/contract-slas/{slaId}` | `sla.manage` | Umbral, penalidad, periodo (solo sin mediciones) |
| `PATCH /api/v1/contract-slas/{slaId}/active` | `sla.manage` | Activar / desactivar |
| `GET /api/v1/contract-slas/{slaId}/compliance-records` | `sla.read` | Historial |
| `POST /api/v1/contract-slas/{slaId}/compliance-records` | `sla.manage` | HU-07-04 (manual) |
| `GET /api/v1/sla/compliance-records` | `sla.read` | HU-07-06 vista global. Filtros `compliant`, `metricCode`, `clientId`, `from`, `to` |

## 9. Jobs
- `SlaMeasurementJob` diario 01:00 America/Lima (HU-07-03), con lock Redis e idempotencia.

## 10. Frontend
- Pestaña "SLA" en el detalle del contrato (`/contratos/:id`), diálogo para agregar SLA y registrar medición manual.
- Vista `/sla` con indicadores de cumplimiento del mes.
- En el portal, el modal del contrato muestra "Disponibilidad ≥ 95 %" (resumen).

## 11. Casos de prueba mínimos
1. Vehículo 1 día en `MANTENIMIENTO` en un mes de 30 días con umbral ≥ 95 % → 96.67 %, cumple.
2. 3 días en mantenimiento → 90 %, incumple, alerta `SLA_INCUMPLIDO`.
3. Ejecutar el job dos veces → una sola medición.
4. Medición manual `TIEMPO_REEMPLAZO` 30 h con umbral ≤ 24 → incumple.
5. Incumplimiento con penalidad 5 % sobre alquiler de S/ 1 680 → la siguiente factura incluye `DESCUENTO` de −S/ 84.00.

## 12. Decisiones abiertas
- ¿Se agregan SLA por defecto al crear un contrato (ej. DISPONIBILIDAD ≥ 95 % mensual)? Propuesta: sí, configurable; pendiente de confirmar con el negocio.
