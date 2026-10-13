# PRD-09 — Alertas, notificaciones IN_APP y jobs del scheduler

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.1 — 2026-10-08 (aprobados 4 tipos de alerta de solicitudes, D-14) |
| Prioridad | Must |
| Depende de | PRD-03, PRD-05, PRD-06, PRD-07, PRD-08 |
| Tablas | `alert`, `alert_notification` |
| Mockups | "Alertas recientes" en Fig. 13 Inicio admin |

## 1. Resumen y problema
Los vencimientos (contratos, facturas, SOAT, mantenimientos) se detectan tarde porque dependen de que alguien revise el Excel. El scheduler del backend evalúa a diario las condiciones de riesgo, crea alertas y las entrega en tiempo real a las personas que deben actuar mediante notificaciones IN_APP por WebSocket (D-10).

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Anticipación | 100 % de contratos y facturas con alerta previa al vencimiento |
| Entrega inmediata | p95 < 2 s entre la creación de la alerta y la aparición en la campana del usuario conectado |
| Sin ruido | 0 alertas duplicadas por la misma causa y fecha |

## 3. Alcance
**Incluye**: generación de alertas por jobs y por eventos, enrutamiento a destinatarios por rol, notificaciones IN_APP en tiempo real, campana con contador de no leídas, bandeja de alertas operativas, resolución/descarte, catálogo de jobs del scheduler.
**Fuera de alcance**: canales EMAIL, SMS y PUSH (D-10; el modelo los soporta para el futuro), preferencias de notificación por usuario.

## 4. Actores y permisos
| Actor | Acceso |
|---|---|
| ADMINISTRADOR, OPERADOR, FINANZAS | `alert.read`, `alert.manage` (bandeja operativa) |
| Todo usuario autenticado (incluido CLIENTE) | Sus propias notificaciones (`/me/notifications`) |

## 5. Historias de usuario

### HU-09-01 Generación de alertas
- Un `AlertService.raise(type, severity, title, message, referencias, triggerDate)` crea la alerta solo si no existe otra `ABIERTA` o `LEIDA` del mismo tipo, misma entidad referenciada y misma `trigger_date` (idempotencia).
- Crea un `alert_notification` (`channel = IN_APP`) por cada destinatario según RN-09-02 y, tras el commit, publica cada una en `/user/queue/notifications` del destinatario.
- Marca `delivery_status = ENVIADA` y `sent_at` al publicar (aunque el usuario no esté conectado; la verá al abrir la campana).

### HU-09-02 Campana de notificaciones
- Icono con contador de no leídas (`read_at IS NULL`). Al llegar una notificación por WebSocket se incrementa y aparece un toast (severidad ALTA/CRITICA con color destacado).
- Panel con las últimas 20, enlace a la entidad (contrato, factura, vehículo...), "Marcar como leída" y "Marcar todas como leídas".
- Al conectar se pide el contador por REST (el WebSocket no reenvía lo perdido).

### HU-09-03 Bandeja de alertas operativas
- Listado de `alert` con filtros por estado, tipo, severidad y fechas; "Alertas recientes" del dashboard (Fig. 13) muestra las 5 últimas abiertas: Tipo, Referencia, Fecha.
- Acciones: marcar `LEIDA`, `RESUELTA` (registra `resolved_by_user_id`, `resolved_at`) o `DESCARTADA` (con motivo en auditoría).
- Algunas alertas se resuelven solas cuando desaparece la causa (RN-09-04).

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-09-01 | Tipos y severidad por defecto: `CONTRATO_POR_VENCER` MEDIA · `CONTRATO_VENCIDO` ALTA · `MANTENIMIENTO_PROGRAMADO` BAJA · `SLA_INCUMPLIDO` ALTA · `FACTURA_POR_VENCER` BAJA · `FACTURA_VENCIDA` ALTA (CRITICA si > 30 días) · `DOCUMENTO_VEHICULO_POR_VENCER` MEDIA (CRITICA si ya venció) · `LICENCIA_CLIENTE_POR_VENCER` MEDIA · `SOLICITUD_NUEVA` MEDIA · `SOLICITUD_APROBADA` BAJA · `SOLICITUD_RECHAZADA` MEDIA · `SOLICITUD_EXPIRADA` MEDIA. Los `SOLICITUD_*` referencian `contract_id` y los genera PRD-06 por evento (no por job). |
| RN-09-02 | Destinatarios (usuarios activos del rol): ver tabla §6.1. El cliente dueño recibe la notificación si tiene `user_account`. |
| RN-09-03 | Las notificaciones de un usuario solo las ve ese usuario (404 en otro caso). |
| RN-09-04 | Autorresolución por el sistema (`resolved_by_user_id = null`): `FACTURA_*` al quedar la factura `PAGADA` o `ANULADA`; `CONTRATO_*` al quedar el contrato `COMPLETADO` o `CANCELADO`; `MANTENIMIENTO_PROGRAMADO` al iniciar o cancelar el mantenimiento; `SOLICITUD_NUEVA` al aprobar, rechazar o expirar la solicitud. `SOLICITUD_APROBADA/RECHAZADA/EXPIRADA` se resuelven al ser leídas por el cliente. |
| RN-09-05 | Cada alerta referencia como máximo una entidad principal mediante las FK opcionales (`vehicle_id`, `contract_id`, `invoice_id`, `maintenance_record_id`, `sla_compliance_record_id`); el título incluye el identificador legible (placa, N° contrato, N° factura). |

### 6.1 Enrutamiento
| Tipo | ADMIN | OPERADOR | FINANZAS | CLIENTE dueño |
|---|:-:|:-:|:-:|:-:|
| `CONTRATO_POR_VENCER` | ✔ | ✔ | | ✔ |
| `CONTRATO_VENCIDO` | ✔ | ✔ | | ✔ |
| `MANTENIMIENTO_PROGRAMADO` | ✔ | ✔ | | |
| `SLA_INCUMPLIDO` | ✔ | ✔ | ✔ | |
| `FACTURA_POR_VENCER` | | | ✔ | ✔ |
| `FACTURA_VENCIDA` | ✔ | | ✔ | ✔ |
| `DOCUMENTO_VEHICULO_POR_VENCER` | ✔ | ✔ | | |
| `LICENCIA_CLIENTE_POR_VENCER` | | ✔ | | ✔ |
| `SOLICITUD_NUEVA` | ✔ | ✔ | | |
| `SOLICITUD_APROBADA` | | | | ✔ |
| `SOLICITUD_RECHAZADA` | | | | ✔ |
| `SOLICITUD_EXPIRADA` | | ✔ | | ✔ |

## 7. Jobs del scheduler
Todos: zona `America/Lima`, lock Redis `fleetsync:lock:job:<nombre>`, idempotentes, procesamiento por lotes, cron configurable por variable de entorno.

| Job | Cron por defecto | Qué hace | PRD |
|---|---|---|---|
| `ContractLifecycleJob` | 00:10 diario (`CONTRACT_LIFECYCLE_CRON`) | `ACTIVO` vencidos → `VENCIDO` + alerta; `PENDIENTE` expirados → `CANCELADO`; alertas `CONTRATO_POR_VENCER` (`CONTRACT_EXPIRY_ALERT_DAYS`) | 06 |
| `PeriodicInvoiceJob` | 00:20 diario (`PERIODIC_INVOICE_CRON`) | Emite facturas de periodos que inician hoy | 08 |
| `InvoiceOverdueJob` | 00:30 diario (`INVOICE_OVERDUE_CRON`) | `VENCIDA` + alertas `FACTURA_VENCIDA` / `FACTURA_POR_VENCER` (`INVOICE_DUE_ALERT_DAYS`) | 08 |
| `SlaMeasurementJob` | 01:00 diario (`SLA_MEASUREMENT_CRON`) | Mide SLA automáticos de periodos cerrados (también atrasados) de contratos en curso o cerrados hace ≤ 40 días; alerta `SLA_INCUMPLIDO` | 07 |
| `KpiSnapshotJob` | 01:30 diario (`KPI_SNAPSHOT_CRON`) | Guarda `metric_snapshot` del día anterior (y semanal/mensual al cierre) | 10 |
| `MaintenanceReminderJob` | 07:00 diario (`MAINTENANCE_REMINDER_CRON`) | Alertas `MANTENIMIENTO_PROGRAMADO` (`MAINTENANCE_ALERT_DAYS`) | 05 |
| `DocumentExpiryJob` | 07:10 diario (`DOCUMENT_EXPIRY_CRON`) | SOAT, revisión técnica, seguro y licencias de clientes con contratos abiertos (`DOCUMENT_EXPIRY_ALERT_DAYS`) | 03, 02 |
| `TelemetryPurgeJob` | 03:00 diario (`TELEMETRY_PURGE_CRON`) | Purga telemetría (`TELEMETRY_RETENTION_DAYS`) en lotes de 5 000 | 04 |
| `TokenCleanupJob` | 03:30 diario | Limpia refresh y reset tokens viejos | 01 |
| `GpsSimulatorJob` | cada `TRACKING_SIMULATOR_INTERVAL_MS` (solo dev) | Simulador GPS | 04 |

Además, en `dev` existe `POST /api/v1/admin/jobs/{jobName}/run` (solo perfil `dev` y rol ADMINISTRADOR) para ejecutar un job manualmente en pruebas y demos.

## 8. Modelo de datos
`alert(id UUID, alert_type, severity, title, message, vehicle_id, contract_id, invoice_id, maintenance_record_id, sla_compliance_record_id, trigger_date, status, resolved_by_user_id, resolved_at, created_at)`.
`alert_notification(id UUID, alert_id, recipient_user_id, channel, delivery_status, attempts, error_message, sent_at, read_at, created_at)` — único (`alert_id`, `recipient_user_id`, `channel`).
Enums: `AlertType` (los 8 del modelo + 4 aprobados en D-14: `SOLICITUD_NUEVA`, `SOLICITUD_APROBADA`, `SOLICITUD_RECHAZADA`, `SOLICITUD_EXPIRADA`), `AlertSeverity { BAJA, MEDIA, ALTA, CRITICA }`, `AlertStatus { ABIERTA, LEIDA, RESUELTA, DESCARTADA }`, `NotificationChannel { EMAIL, SMS, PUSH, IN_APP }` (solo `IN_APP` en uso), `DeliveryStatus { PENDIENTE, ENVIADA, FALLIDA }`.

## 9. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/alerts` | `alert.read` | HU-09-03. Filtros `status`, `type`, `severity`, `from`, `to` |
| `GET /api/v1/alerts/{id}` | `alert.read` | |
| `POST /api/v1/alerts/{id}/read` | `alert.manage` | |
| `POST /api/v1/alerts/{id}/resolve` | `alert.manage` | |
| `POST /api/v1/alerts/{id}/dismiss` | `alert.manage` | Body `{ reason }` |
| `GET /api/v1/me/notifications` | autenticado | Paginado; `unreadOnly` |
| `GET /api/v1/me/notifications/unread-count` | autenticado | |
| `POST /api/v1/me/notifications/{id}/read` | autenticado | Solo propias |
| `POST /api/v1/me/notifications/read-all` | autenticado | |

## 10. Tiempo real
Destino `/user/queue/notifications` (ver `CLAUDE.md` §8). Payload:
```json
{ "type": "NOTIFICATION", "notificationId": "…", "alertId": "…", "alertType": "FACTURA_VENCIDA",
  "severity": "ALTA", "title": "Factura B001-00000870 vencida",
  "message": "El cliente Jorge Salas tiene un saldo vencido de S/ 3,580.00",
  "link": { "entity": "invoice", "id": "…" }, "occurredAt": "2026-10-08T05:30:00Z" }
```
Se publica vía Redis Pub/Sub con `userId` del destinatario en el envelope, y la instancia que tenga la sesión la entrega con `convertAndSendToUser`.

## 11. Frontend
- `NotificationBellComponent` en el header de ambos layouts (staff y portal).
- Bandeja `/alertas` (staff) con acciones según `alert.manage`.
- Widget "Alertas recientes" en el dashboard (PRD-10).

## 12. Casos de prueba mínimos
1. Ejecutar `InvoiceOverdueJob` dos veces → una alerta `FACTURA_VENCIDA` por factura.
2. La alerta `FACTURA_VENCIDA` genera notificaciones para ADMIN, FINANZAS y el cliente dueño; no para OPERADOR.
3. Pagar la factura completa → la alerta pasa a `RESUELTA` automáticamente.
4. Usuario A intenta marcar como leída una notificación de B → 404.
5. Notificación publicada solo después del commit (si la transacción falla, no se envía).
6. CLIENTE `GET /alerts` → 403; `GET /me/notifications` → 200.

## 13. Implementación (etapa 6, 2026-10-08)
- Backend: `websocket/` (`WebSocketConfig`, `StompAuthChannelInterceptor`, `RealtimeDestinations`, `RealtimePublisher`, `RealtimeRedisListener`, `RealtimeEventListener`), `AlertService` + `AlertRouting` (tabla §6.1), `UserNotificationService`, `AlertController`, `MyNotificationController`, `AdminJobController` (`ManualJob`).
- Frontend: `RealtimeService` (`@stomp/rx-stomp`), `NotificationCenter`, `fs-notification-bell` en ambos layouts, bandeja `/alertas` con indicador "En vivo".
- Ajustes respecto a lo escrito arriba:
  - `raise` exige una transacción activa (`Propagation.MANDATORY`) y referencia como máximo una entidad; la idempotencia compara tipo + entidad (las FK no indicadas deben ser null) + `trigger_date` entre alertas `ABIERTA`/`LEIDA`.
  - El cliente dueño se obtiene del contrato o de la factura referenciados; solo se notifica si tiene cuenta activa.
  - `from`/`to` de `GET /alerts` filtran por `trigger_date`. Orden por defecto: `createdAt` descendente.
  - `POST /alerts/{id}/read` solo desde `ABIERTA`; `resolve` y `dismiss` desde `ABIERTA` o `LEIDA` (si no, 422 `INVALID_STATUS_TRANSITION`). `dismiss` guarda el motivo en auditoría y registra quién descartó en `resolved_by_user_id`.
  - `POST /me/notifications/read-all` responde `{ "updated": n }`.
  - `/admin/jobs` existe solo con `fleetsync.jobs.manual-trigger-enabled=true` (perfiles dev y test); `GET /admin/jobs` lista los nombres.
  - El seed crea la alerta `FACTURA_VENCIDA` de B001-00000870 mediante `AlertService` (notifica a ADMINISTRADOR y FINANZAS; Jorge Salas no tiene cuenta).
- Pruebas: `AlertIT` (casos 1, 2, 3, 4 y 6, bandeja, jobs) y `RealtimeIT` con un cliente STOMP real (CONNECT sin token, SUBSCRIBE sin permiso o a `/user/{otro}`, entrega solo a destinatarios y solo después del commit — caso 5 —, `/topic/fleet.status`).

### Etapa 9 (2026-10-08)
- `DocumentExpiryJob` + `ExpiryAlertService`: una alerta `DOCUMENTO_VEHICULO_POR_VENCER` por documento y fecha de vencimiento (CRITICA si ya venció); dos documentos que vencen el mismo día en el mismo vehículo comparten alerta. Licencias: `LICENCIA_CLIENTE_POR_VENCER` sobre el contrato abierto del cliente (ALTA si ya venció; notifica a OPERADOR y al cliente).
- Ambos jobs implementan `ManualJob` (`maintenance-reminder`, `document-expiry`).

### Etapa 10 (2026-10-09)
- `SlaMeasurementJob` implementa `ManualJob` (`sla-measurement`). `SLA_INCUMPLIDO` referencia `sla_compliance_record_id` y su mensaje indica la penalidad y si se descontará en la siguiente factura.

### Etapa 11 (2026-10-09)
- `KpiSnapshotJob` implementa `ManualJob` (`kpi-snapshot`).

## 14. Decisiones abiertas
- ~~Notificaciones del flujo de solicitudes~~ → resuelto con D-14.
