# PRDs — FleetSync

Product Requirements Documents del sistema de gestión de alquiler de flotas vehiculares.
Fuente: informe *Grupo1_Avance01_Alquiler_Flotas_Vehiculares.pdf* (avance 01, UTP 2026-II), `database/modelo_logico.sql` y las decisiones del equipo registradas abajo.

> Para la IA: leer primero `CLAUDE.md`, luego este índice y después solo el PRD del módulo en el que se trabaja. Los IDs `HU-XX-NN` (historias) y `RN-XX-NN` (reglas de negocio) se citan en commits, pruebas y comentarios de PR.

## 1. Índice

| PRD | Módulo | Tablas principales | Prioridad | Depende de |
|---|---|---|---|---|
| [PRD-01](PRD-01-autenticacion-seguridad.md) | Autenticación, usuarios, roles, permisos y auditoría | `role`, `permission`*, `role_permission`*, `user_account`, `refresh_token`, `password_reset_token`, `audit_log` | Must | — |
| [PRD-02](PRD-02-clientes.md) | Clientes y perfil del cliente | `client` | Must | 01 |
| [PRD-03](PRD-03-flota-vehiculos.md) | Flota: catálogos, vehículos, imágenes, estados | `vehicle_brand`, `vehicle_model`, `vehicle_category`, `vehicle`, `vehicle_image`, `vehicle_status_history` | Must | 01 |
| [PRD-04](PRD-04-monitoreo-tiempo-real.md) | Monitoreo GPS en tiempo real (WebSocket + Redis) | `vehicle_telemetry`, `vehicle` | Must | 01, 03 |
| [PRD-05](PRD-05-mantenimiento.md) | Mantenimiento de vehículos | `maintenance_record` | Should | 03 |
| [PRD-06](PRD-06-contratos.md) | Contratos, solicitudes y actas de entrega/devolución | `contract` (+2 columnas*), `vehicle_inspection` | Must | 02, 03 |
| [PRD-07](PRD-07-sla.md) | Acuerdos de nivel de servicio (SLA) | `sla_metric`, `contract_sla`, `sla_compliance_record` | Should | 06 |
| [PRD-08](PRD-08-facturacion-pagos.md) | Facturación, pagos y cuentas por cobrar | `invoice`, `invoice_item`, `payment` | Must | 06 |
| [PRD-09](PRD-09-alertas-notificaciones.md) | Alertas, notificaciones IN_APP y jobs del scheduler | `alert`, `alert_notification` | Must | 03–08 |
| [PRD-10](PRD-10-dashboard-reportes.md) | Dashboard de KPIs y reportes | `metric_definition`, `metric_snapshot` + consultas | Must | 03, 06, 08 |

\* Tablas o columnas nuevas respecto al modelo lógico (aprobadas: D-03, D-13).

## 2. Orden de implementación sugerido

```
Fase 0  Base técnica      → entidades de todos los módulos, DataSeeder (catálogos), manejo de errores, PageResponse, Swagger
Fase 1  PRD-01            → login, refresh, logout, register, /me, permisos, rate limiting
Fase 2  PRD-03 → PRD-02   → catálogos y vehículos; clientes y perfil
Fase 3  PRD-06 → PRD-08   → ciclo de contrato completo + facturas y pagos (núcleo del negocio)
Fase 4  PRD-04            → telemetría, simulador, WebSocket, mapa
Fase 5  PRD-09 → PRD-05   → scheduler, alertas, notificaciones; mantenimiento
Fase 6  PRD-07 → PRD-10   → SLA; dashboard y reportes
```

Cada fase entrega backend + pruebas + pantallas Angular de ese módulo.

## 3. Decisiones del equipo (registro)

| # | Decisión | Fecha |
|---|---|---|
| D-01 | Motor en ejecución: **PostgreSQL 16**. `modelo_logico.sql` (MySQL) es solo referencia. | 2026-10-08 |
| D-02 | PKs **UUID** en todas las entidades. | 2026-10-08 |
| D-03 | Permisos en tablas **`permission` + `role_permission`**, cargadas por `DataSeeder`. | 2026-10-08 |
| D-04 | Refresh tokens en la tabla **`refresh_token`** (hash SHA-256, rotación). Redis para rate limit, denylist, caché y Pub/Sub. | 2026-10-08 |
| D-05 | Esquema generado por **Hibernate `ddl-auto=update`**; vistas → consultas JPQL; seeds → `DataSeeder`. | 2026-10-08 |
| D-06 | El registro pide **tipo y número de documento**; la licencia se completa en "Mi perfil" antes de solicitar. | 2026-10-08 |
| D-07 | Telemetría: **endpoint de ingesta con API key + simulador** (perfil dev). | 2026-10-08 |
| D-08 | Solicitud del cliente → contrato **PENDIENTE**, aprobación del operador, entrega con acta. | 2026-10-08 |
| D-09 | Facturas **automáticas** según `billing_frequency` + factura de cargos extra al devolver. | 2026-10-08 |
| D-10 | Canal de notificación en alcance: solo **IN_APP por WebSocket**. EMAIL, SMS y PUSH fuera de alcance. | 2026-10-08 |
| D-11 | **Sin pagos en línea**: Finanzas registra los pagos; el cliente solo consulta. | 2026-10-08 |
| D-12 | Prefijo de API `/api/v1`; errores con `ProblemDetail`. | 2026-10-08 |
| D-13 | `contract` agrega `approved_at` y `approved_by_user_id` (FK `user_account`) para registrar la aprobación de solicitudes. | 2026-10-08 |
| D-14 | `alert.alert_type` agrega `SOLICITUD_NUEVA`, `SOLICITUD_APROBADA`, `SOLICITUD_RECHAZADA`, `SOLICITUD_EXPIRADA`. | 2026-10-08 |
| D-15 | Tras cada cambio de código se actualiza el grafo de graphify y, si cambia el comportamiento, la documentación (`CLAUDE.md` §13). | 2026-10-08 |

## 4. Catálogo de permisos

Nomenclatura `<recurso>.<acción>`. Se cargan en `permission` con su `module`. Fuente en código: `security/PermissionCatalog` (mantener ambos sincronizados).

| Permiso | Módulo | Descripción |
|---|---|---|
| `user.read` | Seguridad | Listar y ver usuarios internos |
| `user.create` | Seguridad | Crear usuarios internos (ADMINISTRADOR, OPERADOR, FINANZAS) |
| `user.update` | Seguridad | Editar usuarios, cambiar rol, restablecer contraseña |
| `user.deactivate` | Seguridad | Activar / desactivar usuarios |
| `role.read` | Seguridad | Ver roles y sus permisos |
| `role.update` | Seguridad | Asignar / quitar permisos a un rol |
| `audit.read` | Seguridad | Consultar la bitácora de auditoría |
| `client.read` | Clientes | Listar y ver clientes |
| `client.create` | Clientes | Registrar clientes (atención presencial) |
| `client.update` | Clientes | Editar datos de clientes |
| `client.block` | Clientes | Bloquear / desbloquear / inactivar clientes |
| `vehicle_catalog.read` | Flota | Ver marcas, modelos y categorías |
| `vehicle_catalog.manage` | Flota | Crear / editar marcas, modelos y categorías |
| `vehicle.read` | Flota | Listar y ver vehículos (vista interna completa) |
| `vehicle.create` | Flota | Registrar vehículos |
| `vehicle.update` | Flota | Editar datos y fotos de vehículos |
| `vehicle.delete` | Flota | Dar de baja lógica un vehículo |
| `vehicle.change_status` | Flota | Cambiar estado operativo manualmente |
| `rental.browse` | Flota | Ver el catálogo de vehículos disponibles para alquilar |
| `tracking.read` | Monitoreo | Ver mapa, posiciones e historial de recorridos |
| `maintenance.read` | Mantenimiento | Ver mantenimientos |
| `maintenance.create` | Mantenimiento | Programar mantenimientos |
| `maintenance.update` | Mantenimiento | Editar, iniciar, completar o cancelar mantenimientos |
| `contract.read` | Contratos | Ver contratos (CLIENTE: solo los suyos) |
| `contract.request` | Contratos | Solicitar un alquiler y cancelar la propia solicitud pendiente (CLIENTE) |
| `contract.create` | Contratos | Crear contratos para cualquier cliente (personal) |
| `contract.update` | Contratos | Editar notas / datos no económicos de un contrato |
| `contract.approve` | Contratos | Aprobar o rechazar solicitudes pendientes |
| `contract.deliver` | Contratos | Registrar acta de entrega (activar contrato) |
| `contract.return` | Contratos | Registrar acta de devolución (cerrar contrato) |
| `contract.cancel` | Contratos | Cancelar contratos (personal) |
| `sla.read` | SLA | Ver SLA y mediciones |
| `sla.manage` | SLA | Definir SLA de contratos y registrar mediciones manuales |
| `invoice.read` | Facturación | Ver facturas (CLIENTE: solo las suyas) |
| `invoice.create` | Facturación | Emitir facturas manuales de cargos adicionales |
| `invoice.void` | Facturación | Anular facturas sin pagos |
| `payment.read` | Facturación | Ver pagos (CLIENTE: solo los suyos) |
| `payment.create` | Facturación | Registrar pagos |
| `payment.void` | Facturación | Anular pagos |
| `alert.read` | Alertas | Ver alertas operativas |
| `alert.manage` | Alertas | Marcar alertas como resueltas o descartadas |
| `dashboard.read` | Reportes | Ver dashboard de KPIs del personal |
| `report.read` | Reportes | Ver reportes (ocupación, ingresos, morosidad) |
| `report.export` | Reportes | Exportar reportes a CSV |

Operaciones sin permiso específico (solo requieren estar autenticado): `GET /auth/me`, "Mi perfil", cambiar la propia contraseña, mis notificaciones, logout.

## 5. Matriz rol × permiso

| Permiso | ADMINISTRADOR | OPERADOR | FINANZAS | CLIENTE |
|---|:-:|:-:|:-:|:-:|
| `user.*`, `role.*`, `audit.read` | ✔ | | | |
| `client.read` | ✔ | ✔ | ✔ | |
| `client.create`, `client.update`, `client.block` | ✔ | ✔ | | |
| `vehicle_catalog.read` | ✔ | ✔ | ✔ | |
| `vehicle_catalog.manage` | ✔ | | | |
| `vehicle.read` | ✔ | ✔ | ✔ | |
| `vehicle.create`, `vehicle.delete` | ✔ | | | |
| `vehicle.update`, `vehicle.change_status` | ✔ | ✔ | | |
| `rental.browse` | ✔ | ✔ | | ✔ |
| `tracking.read` | ✔ | ✔ | | |
| `maintenance.*` | ✔ | ✔ | | |
| `contract.read` | ✔ | ✔ | ✔ | ✔ (propios) |
| `contract.request` | | | | ✔ |
| `contract.create`, `contract.update`, `contract.approve`, `contract.deliver`, `contract.return`, `contract.cancel` | ✔ | ✔ | | |
| `sla.read` | ✔ | ✔ | ✔ | |
| `sla.manage` | ✔ | ✔ | | |
| `invoice.read`, `payment.read` | ✔ | ✔ | ✔ | ✔ (propios) |
| `invoice.create`, `invoice.void`, `payment.create`, `payment.void` | ✔ | | ✔ | |
| `alert.read`, `alert.manage` | ✔ | ✔ | ✔ | |
| `dashboard.read`, `report.read` | ✔ | ✔ | ✔ | |
| `report.export` | ✔ | | ✔ | |

El rol ADMINISTRADOR recibe **todos** los permisos del catálogo, incluidos los que se agreguen en el futuro (el `DataSeeder` los sincroniza).

## 6. Glosario

| Término | Significado |
|---|---|
| Solicitud | Contrato en estado `PENDIENTE` creado por el cliente desde el portal. |
| Acta de entrega / devolución | Registro `vehicle_inspection` (`ENTREGA` / `DEVOLUCION`) con km, combustible y estado del vehículo. |
| Moroso | Cliente con al menos una factura no anulada con saldo > 0 y `due_date` < hoy. Se calcula. |
| Snapshot de tarifa | `contract.daily_rate` copia la tarifa del vehículo al crear el contrato; cambios futuros no la alteran. |
| Ocupación | Vehículos `ALQUILADO` / vehículos activos × 100. |
| IN_APP | Notificación entregada al usuario por WebSocket y visible en la campana de la app. |

## 7. Plantilla de cada PRD

1. Resumen y problema · 2. Objetivos y métricas · 3. Alcance · 4. Actores y permisos · 5. Historias de usuario (HU) con criterios de aceptación · 6. Reglas de negocio (RN) · 7. Modelo de datos · 8. API REST · 9. Tiempo real / jobs (si aplica) · 10. Frontend · 11. Requisitos no funcionales · 12. Casos de prueba mínimos · 13. Decisiones abiertas

## 8. Estado de implementación (repaso final, etapa 12 — 2026-10-09)
Todas las historias de usuario de los 10 PRD están **implementadas** (backend, frontend y pruebas); los ajustes de cada módulo están en la sección "Implementación" de su PRD. Lo que no se implementó queda así:

| PRD | Estado | Pendiente o fuera de alcance |
|---|---|---|
| PRD-01 Autenticación y seguridad | HU-01-01 a 01-10 ✅ | Fuera de alcance: OAuth, 2FA, correos (el restablecimiento es asistido por el administrador), roles nuevos. Agregado en la etapa 12: primer administrador por `ADMIN_BOOTSTRAP_EMAIL/PASSWORD` |
| PRD-02 Clientes | HU-02-01 a 02-06 ✅ | — |
| PRD-03 Flota | HU-03-01 a 03-09 ✅ | — |
| PRD-04 Monitoreo | HU-04-01 a 04-06 ✅ | — |
| PRD-05 Mantenimiento | HU-05-01 a 05-05 ✅ | **Pendiente**: RN-05-05 (sugerencia por `next_service_km`; el dato se guarda) |
| PRD-06 Contratos | HU-06-01 a 06-12 ✅ | Fuera de alcance: copia firmada escaneada (`document_url`) |
| PRD-07 SLA | HU-07-01 a 07-06 ✅ | **Decisión abierta**: SLA por defecto al crear un contrato |
| PRD-08 Facturación y pagos | HU-08-01 a 08-11 ✅ | Fuera de alcance: `NOTA_CREDITO`, facturación electrónica SUNAT |
| PRD-09 Alertas | HU-09-01 a 09-03 ✅ | Fuera de alcance: canales EMAIL, SMS y PUSH (solo IN_APP) |
| PRD-10 Dashboard y reportes | HU-10-01 a 10-07 ✅ | **Pendiente**: recálculo de snapshots por rango (`?from=&to=`). Decisión abierta: nombres finales de los KPIs |
