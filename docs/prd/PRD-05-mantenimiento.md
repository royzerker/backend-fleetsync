# PRD-05 — Mantenimiento de vehículos

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Should |
| Depende de | PRD-03 |
| Tablas | `maintenance_record`, `vehicle`, `vehicle_status_history` |
| Mockups | Sin wireframe propio (KPI "Mantenimientos" en Fig. 13) |

## 1. Resumen y problema
Los mantenimientos se olvidan o se cruzan con alquileres porque se anotan en papel. Este módulo programa y registra mantenimientos preventivos, correctivos e inspecciones, y sincroniza automáticamente el estado del vehículo con el taller.

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Ningún mantenimiento olvidado | 100 % de mantenimientos programados con alerta previa (PRD-09) |
| Cumplimiento | KPI "Mantenimientos a tiempo" (PRD-07 / PRD-10) ≥ 90 % |
| Costos visibles | Costo total de mantenimiento por vehículo y por mes disponible en el detalle del vehículo |

## 3. Alcance
**Incluye**: programar, editar, iniciar, completar y cancelar mantenimientos; costo, taller y kilometraje; próximo servicio sugerido; listado y calendario.
**Fuera de alcance**: inventario de repuestos, órdenes de compra, integración con talleres.

## 4. Actores y permisos
| Actor | Permisos |
|---|---|
| ADMINISTRADOR, OPERADOR | `maintenance.read`, `maintenance.create`, `maintenance.update` |

## 5. Historias de usuario

### HU-05-01 Programar mantenimiento
- Campos: vehículo, tipo (`PREVENTIVO`, `CORRECTIVO`, `INSPECCION`), fecha programada, taller, descripción, km objetivo (`next_service_km` opcional).
- `scheduled_date` ≥ hoy (salvo `CORRECTIVO`, que puede registrarse con fecha de hoy).
- Advertencia (no bloqueo) si la fecha cae dentro de un contrato `PENDIENTE` o `ACTIVO` del vehículo; el operador confirma.
- Estado inicial `PROGRAMADO`; `created_by_user_id` = usuario autenticado.

### HU-05-02 Iniciar mantenimiento
- `PROGRAMADO → EN_PROCESO`, registra `started_at` y `mileage_km` (por defecto el km actual del vehículo).
- El vehículo pasa a `MANTENIMIENTO` mediante `VehicleStatusService` (historial + evento WS).
- Si el vehículo está `ALQUILADO` → 422 `VEHICLE_RENTED` (primero debe devolverse). Si tiene una solicitud `PENDIENTE` → 422 `VEHICLE_HAS_PENDING_CONTRACT`.

### HU-05-03 Completar mantenimiento
- `EN_PROCESO → COMPLETADO`, registra `completed_at`, `cost`, `next_service_km` y notas.
- Si no quedan otros mantenimientos `EN_PROCESO` del vehículo, el vehículo vuelve a `DISPONIBLE` (salvo que el operador elija `FUERA_DE_SERVICIO`, con motivo).
- Si `mileage_km` registrado > `vehicle.mileage_km`, actualiza el kilometraje del vehículo.

### HU-05-04 Cancelar mantenimiento
- `PROGRAMADO | EN_PROCESO → CANCELADO` con motivo (en `description`). Si estaba `EN_PROCESO`, aplica la misma regla de retorno de estado que HU-05-03.

### HU-05-05 Listar y consultar
- Listado filtrable por vehículo, estado, tipo y rango de fechas; vista calendario mensual.
- En el detalle del vehículo (PRD-03): historial de mantenimientos con costo acumulado.

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-05-01 | Transiciones válidas: `PROGRAMADO → EN_PROCESO → COMPLETADO`; `PROGRAMADO | EN_PROCESO → CANCELADO`. Otras → 422 `INVALID_STATUS_TRANSITION`. |
| RN-05-02 | `completed_at ≥ started_at`; `cost ≥ 0` (escala 2). |
| RN-05-03 | No se edita un mantenimiento `COMPLETADO` o `CANCELADO` (solo lectura). |
| RN-05-04 | `maintenance_record` no se elimina físicamente (FK `ON DELETE RESTRICT` desde vehículo). |
| RN-05-05 | Al completar un `PREVENTIVO` con `next_service_km`, el sistema sugiere (no crea) el próximo mantenimiento cuando el odómetro se acerque a ese km (alerta PRD-09, opcional). |

## 7. Modelo de datos
`maintenance_record(id UUID, vehicle_id, maintenance_type, status, scheduled_date, started_at, completed_at, mileage_km, next_service_km, workshop_name, cost, description, created_by_user_id, created_at, updated_at)`
Enums: `MaintenanceType { PREVENTIVO, CORRECTIVO, INSPECCION }`, `MaintenanceStatus { PROGRAMADO, EN_PROCESO, COMPLETADO, CANCELADO }`.

## 8. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/maintenance-records` | `maintenance.read` | Filtros `vehicleId`, `status`, `type`, `from`, `to` |
| `GET /api/v1/maintenance-records/{id}` | `maintenance.read` | |
| `POST /api/v1/maintenance-records` | `maintenance.create` | HU-05-01 |
| `PUT /api/v1/maintenance-records/{id}` | `maintenance.update` | Solo `PROGRAMADO` |
| `POST /api/v1/maintenance-records/{id}/start` | `maintenance.update` | HU-05-02 |
| `POST /api/v1/maintenance-records/{id}/complete` | `maintenance.update` | HU-05-03 |
| `POST /api/v1/maintenance-records/{id}/cancel` | `maintenance.update` | HU-05-04 |
| `GET /api/v1/vehicles/{id}/maintenance-records` | `maintenance.read` | Historial por vehículo |

## 9. Jobs
- Alerta `MANTENIMIENTO_PROGRAMADO` `MAINTENANCE_ALERT_DAYS` días antes de `scheduled_date` (ver PRD-09).

## 10. Frontend
| Pantalla | Ruta |
|---|---|
| Mantenimientos (tabla + calendario) | `/flota/mantenimientos` |
| Formulario programar/editar | diálogo |
| Acciones Iniciar / Completar / Cancelar | botones según estado y permiso, con diálogo de confirmación |

## 11. Casos de prueba mínimos
1. Iniciar mantenimiento de vehículo `ALQUILADO` → 422.
2. Iniciar cambia el vehículo a `MANTENIMIENTO` y escribe historial.
3. Completar con otro mantenimiento `EN_PROCESO` del mismo vehículo → el vehículo sigue en `MANTENIMIENTO`.
4. Completar actualiza `vehicle.mileage_km` solo si es mayor.
5. Editar un `COMPLETADO` → 422.

## 12. Implementación (etapa 9, 2026-10-08)
- Backend: `MaintenanceService` (+ `MaintenanceController`), `MaintenanceReminderJob` (`maintenance-reminder`, `MAINTENANCE_REMINDER_CRON`). El estado del vehículo cambia siempre por `VehicleStatusService` (historial, auditoría y `/topic/fleet.status`).
- Frontend: `/flota/mantenimientos` (tabla y calendario mensual de lunes a domingo; clic en un día para programar), diálogos de programar/editar y completar, panel "Mantenimientos" con costo acumulado en el detalle del vehículo. Las acciones viven en `MaintenanceActions` (reutilizable).
- Ajustes respecto a lo escrito arriba:
  - Advertencia de HU-05-01: si la fecha cae en un contrato `PENDIENTE`/`ACTIVO`/`VENCIDO` del vehículo responde 409 `MAINTENANCE_OVERLAPS_CONTRACT`; se confirma reenviando con `confirmOverlap = true`.
  - `scheduled_date ≥ hoy` para todos los tipos (también `CORRECTIVO`).
  - Completar con `outOfService = true` exige `outOfServiceReason` (422 `OUT_OF_SERVICE_REASON_REQUIRED`) y deja el vehículo `FUERA_DE_SERVICIO`.
  - Notas al completar y motivo al cancelar se agregan a `description`.
  - Iniciar o cancelar resuelve la alerta `MANTENIMIENTO_PROGRAMADO` (RN-09-04).
  - RN-05-05 (sugerencia por `next_service_km`) queda pendiente: `next_service_km` se guarda pero aún no genera alertas.
- Pruebas: `MaintenanceIT` (casos 1–5, advertencia, recordatorio, documentos, seed HLX-900).

## 13. Decisiones abiertas
- Ninguna.
