# Plan de implementación — FleetSync

Plan por etapas para construir FleetSync desde cero a partir de `CLAUDE.md` y `docs/prd/`.
Cada etapa termina en un estado **ejecutable y demostrable**. Marcar las casillas al completar.

> Para la IA: antes de empezar una etapa, leer su sección completa, los PRDs que cita y `CLAUDE.md`. Trabajar una tarea a la vez, en orden. Al terminar cada tarea aplicar `CLAUDE.md` §13 (grafo + documentación).

## Resumen

| Etapa | Nombre | PRDs | Tamaño | Resultado demostrable |
|---|---|---|---|---|
| 0 ✅ | Base técnica del backend | — | M | App arranca con PostgreSQL + Redis, Swagger visible, errores `ProblemDetail` |
| 1 ✅ | Modelo de datos y DataSeeder | todos (§7) | L | Esquema completo generado en PostgreSQL con datos de demo |
| 2 ✅ | Seguridad | 01 | L | Login/registro/refresh/logout, permisos y rate limit funcionando |
| 3 ✅ | Frontend base | 01 | M | Angular con login, registro, layouts por rol y guards |
| 4 ✅ | Flota | 03 | M | CRUD de vehículos, catálogos, fotos, cambio de estado, catálogo de alquiler |
| 5 ✅ | Clientes | 02 | S | Tabla de clientes con morosidad, ficha, "Mi perfil" |
| 6 ✅ | Infraestructura de eventos y notificaciones | 09 (parte 1) | M | WebSocket autenticado, Redis Pub/Sub, alertas y campana en vivo |
| 7 ✅ | Monitoreo en tiempo real | 04 | M | Mapa con vehículos moviéndose (simulador) |
| 8 ✅ | Contratos y facturación | 06, 08 | XL | Ciclo completo solicitud → entrega → facturas → pagos → devolución |
| 9 ✅ | Mantenimiento y jobs de vencimientos | 05, 09 (parte 2) | M | Mantenimientos sincronizados con el estado del vehículo + alertas de documentos |
| 10 | SLA | 07 | M | SLA por contrato, medición automática, descuentos en factura |
| 11 | Dashboard y reportes | 10 | M | Dashboard en vivo, 3 reportes con exportación CSV |
| 12 | Cierre y endurecimiento | todos | M | Revisión de seguridad, pruebas end-to-end, guion de demo |

Tamaños orientativos: S ≈ 1–2 días, M ≈ 3–5 días, L ≈ 1–1.5 semanas, XL ≈ 2 semanas (una persona).

### Trabajo en paralelo (equipo de 3)
Después de la etapa 2, el trabajo se puede repartir en tres líneas que se integran por contratos de API ya definidos en los PRDs:
- **Línea A — Núcleo backend**: 4 → 5 → 8 → 10
- **Línea B — Tiempo real y operaciones**: 6 → 7 → 9 → 11 (backend)
- **Línea C — Frontend**: 3 → pantallas de cada etapa a medida que sus endpoints existen (usar Swagger como contrato)

### Flujo de Git
- Rama por etapa desde `dev`: `feature/etapa-04-flota`. Commits pequeños citando IDs (`feat(flota): HU-03-05 cambio de estado`).
- PR a `dev` al cerrar la etapa con su checklist de "Terminado" completo. `main` solo recibe versiones demostrables.

---

## Etapa 0 — Base técnica del backend ✅ (2026-10-08)
**Objetivo**: un esqueleto sólido sobre el que todos los módulos se apoyan igual.

### Tareas
- [x] **pom.xml**: Spring Boot 4.0.0 → **4.0.8**; starters con nombres de Boot 4 (`webmvc`, `webmvc-test`, `security-test`); `websocket`, `actuator`, `cache`, `configuration-processor`; springdoc **3.0.3** (línea compatible con Boot 4.0); Testcontainers 2.x (`testcontainers-postgresql`, `testcontainers-junit-jupiter`, `spring-boot-testcontainers`). Redis en pruebas con `GenericContainer` (no hizo falta `testcontainers-redis`).
- [x] **application.properties**: lee `.env` (`spring.config.import` de `backend/.env` e `infra/.env`), UTC en Hibernate, `spring.sql.init` diferido, CORS, paginación máx. 100, todas las variables de `infra/.env.example` en `FleetsyncProperties` (record validado).
- [x] Perfiles `dev` (`application-dev.properties`: Swagger, health detallado) y `test` (`src/test/resources/application-test.properties`). Perfil por defecto: `dev`.
- [x] `schema-postgresql.sql` con las 4 secuencias + `SequenceService` (`BusinessSequence`).
- [x] `exception/`: `GlobalExceptionHandler` + `ApiException`, `ResourceNotFoundException` (404), `ConflictException` (409), `BusinessRuleException` (422), `ProblemDetails`; validación (400 con `errors`), JSON mal formado, optimistic lock, integridad, 401, 403 y 500 sin filtrar detalles.
- [x] `dto/response/PageResponse<T>`.
- [x] `config/RedisConfig` (JSON, prefijo `fleetsync:`, TTL por caché en `CacheNames`).
- [x] `config/OpenApiConfig` (esquema Bearer JWT).
- [x] `config/SchedulingConfig` + `scheduler/JobLockService` (lock Redis con liberación segura y fail-open).
- [x] Adicional: `config/TimeConfig` (`Clock` en America/Lima) y `security/SecurityConfig` base (stateless, lista pública, CORS, `PasswordEncoder`, 401/403 como `ProblemDetail` vía `ProblemDetailSecurityHandler`).
- [x] Base de pruebas: `support/TestcontainersConfiguration` + `AbstractIntegrationTest`. `./mvnw test` ejecuta `*Test` y `*IT`.
- [x] `docker compose up -d` + `mvnw spring-boot:run` arrancan sin errores; `/actuator/health` = UP.

### Terminado cuando
- [x] La app arranca contra PostgreSQL y Redis de `infra/`, Swagger UI abre en `dev`.
- [x] Una prueba verifica el formato `ProblemDetail` de un 404 y un 400 (`GlobalExceptionHandlerTest`, 8 casos).
- [x] `graphify update .` ejecutado; `CLAUDE.md` §2.1, §7 y §11 actualizados.

Resultado: 18 pruebas en verde (10 unitarias + 8 de integración con Testcontainers).

---

## Etapa 1 — Modelo de datos y DataSeeder ✅ (2026-10-08)
**Objetivo**: traducir todo `modelo_logico.sql` (+ D-03, D-13, D-14) a entidades JPA de una sola vez, para que los módulos siguientes solo agreguen lógica.

### Tareas
- [x] `entity/enums/`: 26 enums (incluye `RoleCode` y `ComparisonOperator` con símbolo y `evaluate`).
- [x] Entidades por módulo (27 + tabla intermedia `role_permission` = 28 tablas), sobre `BaseEntity` (UUID, `equals/hashCode` por id):
  - [x] Seguridad: `Role`, `Permission`, `UserAccount`, `RefreshToken`, `PasswordResetToken`, `AuditLog` (`jsonb`)
  - [x] Clientes: `Client`
  - [x] Flota: `VehicleBrand`, `VehicleModel`, `VehicleCategory`, `Vehicle` (`@Version`), `VehicleImage`, `VehicleStatusHistory`, `VehicleTelemetry`, `MaintenanceRecord`
  - [x] Contratos: `Contract` (`@Version`, `approvedAt`, `approvedBy`), `VehicleInspection`, `SlaMetric`, `ContractSla`, `SlaComplianceRecord`
  - [x] Facturación: `Invoice` (`@Version`, líneas en cascada PERSIST), `InvoiceItem` (`lineTotal` calculado), `Payment`
  - [x] Alertas y KPIs: `Alert`, `AlertNotification`, `MetricDefinition`, `MetricSnapshot`
- [x] 27 repositories con búsquedas por clave natural (las consultas de negocio se agregan en cada etapa).
- [x] `security/PermissionCatalog`: 44 permisos + matriz por defecto.
- [x] `DataSeeder` + `config/seed/` (`SecuritySeeder`, `ReferenceDataSeeder`, `DemoDataSeeder`), idempotente:
  - [x] Catálogos (todos los perfiles): 4 roles, 44 permisos (ADMIN 44, OPERADOR 28, FINANZAS 16, CLIENTE 5), 5 categorías, 4 marcas, 9 modelos, 4 métricas SLA, 6 KPIs.
  - [x] Demo (`dev`/`test` + `SEED_DEMO_DATA`): 4 usuarios, 4 clientes, 5 vehículos (+ historial inicial), 3 contratos (+ aprobación y acta de entrega), 3 SLA, 2 facturas con ítems, 2 pagos, 2 mantenimientos, 1 alerta. `CTR-2026-001042` = 3 540.00.
- [x] Pruebas: `SchemaIT` (tablas, UUID, nombres de constraints e índices, columnas D-13, `timestamptz`), `DataSeederIT` (conteos, matriz, idempotencia, correcciones, montos del seed), `EntityMappingIT` (`jsonb`, `@Version`, CHECK de enums, `role_permission`).

### Terminado cuando
- [x] Todas las tablas existen en PostgreSQL con sus FK, únicos e índices.
- [x] Reiniciar la app no duplica datos (verificado con dos arranques sobre la BD de `infra/`).
- [x] `graphify update .`; `CLAUDE.md` §2.2, §5.2 y §5.3 actualizados.

Resultado: 35 pruebas en verde. Corrección al modelo detectada: `invoice.document_type` pasa a longitud 12 (`NOTA_CREDITO`).

---

## Etapa 2 — Seguridad (PRD-01) ✅ (2026-10-08)
**Objetivo**: autenticación y autorización completas antes de exponer cualquier dato.

### Tareas
- [x] `JwtService` (HS256, claims de RN-01-03, falla al arrancar si `JWT_SECRET` no tiene 256 bits), `JwtAuthenticationFilter`, `SecurityConfig` (stateless, CORS, lista pública cerrada), `ProblemDetailSecurityHandler` (401/403 como `ProblemDetail`).
- [x] `CustomUserDetailsService` + `PermissionCacheService` (Redis) → autoridades = permisos + `ROLE_<code>`.
- [x] `CurrentUserProvider` y `UserPrincipal`.
- [x] Refresh tokens opacos con hash SHA-256, rotación y detección de reutilización (RN-01-04).
- [x] `TokenDenylistService` (Redis) para logout; fail-closed en escrituras si Redis cae.
- [x] `RateLimitFilter` + `RateLimitService` (Redis; API por usuario/IP y AUTH por IP) y `LoginAttemptService` (bloqueo por cuenta, 423).
- [x] `AuthController`: register, login, refresh, logout, me, cambio de contraseña, reset-password.
- [x] `UserController`, `RoleController` (roles + permisos) con la regla del último administrador.
- [x] Restablecimiento asistido (HU-01-08).
- [x] `AuditService` + `AuditLogController` (HU-01-10).
- [x] `TokenCleanupJob`.
- [x] Prueba de arquitectura `SecurityArchitectureIT`.
- [x] Casos de prueba de PRD-01 §12 (`AuthControllerIT`, `UserAdminIT`, `RolePermissionIT`, `AuditLogIT`, `RateLimitIT`, `JwtServiceTest`, `RequestValidationTest`, `UserServiceImplTest`).
- [ ] Rate limit TRACKING por dispositivo → se completa en la etapa 7 (el tipo ya existe en `RateLimitService`).

### Terminado cuando
- [x] Login con `admin@fleetsync.com`, uso del token y logout que lo invalida (verificado con curl contra la BD de dev).
- [x] Casos 1–9 de PRD-01 pasan.
- [x] `graphify update .`; PRD-01 (HU-01-02, HU-01-06, HU-01-08, §9) y `CLAUDE.md` (§2.2, §4, §6.4) actualizados.

Resultado: 99 pruebas en verde.

---

## Etapa 3 — Frontend base ✅ (2026-10-08)
**Objetivo**: la aplicación Angular con autenticación lista para recibir las pantallas de cada módulo.

### Tareas
- [x] `frontend/` con Angular CLI 22 (standalone, zoneless, routing, SCSS, TypeScript estricto, Vitest) + Angular Material 22. Sin SSR. Proxy `/api` y `/ws` → backend.
- [x] Sistema visual con `ui-ux-pro-max` (paleta navy/slate + azul de acción, Lexend + Source Sans 3, densidad alta) documentado en `docs/design-system.md`; tema Material 3 alineado con los tokens.
- [x] `core/auth`: `AuthService` (signals), `TokenStorage`, guards `authGuard`, `guestGuard`, `staffGuard`, `clientGuard`, `permissionGuard`, directiva `*fsHasPermission`.
- [x] `core/interceptors`: JWT, refresh único compartido en 401, avisos globales de error (`ProblemDetail` → `ApiError`).
- [x] `shared`: `status-badge`, `page-header`, `confirm-dialog`, pipes `penCurrency` y `limaDate`, validadores espejo del backend y mapeo de errores del servidor a campos. Paginador en español.
- [x] Layout único `Shell` (personal y portal) con menú filtrado por permisos, drawer en < 1024 px y menú de usuario (cambiar contraseña, cerrar sesión).
- [x] Pantallas: Login (Fig. 7), Crear cuenta (Fig. 8 + documento), Restablecer contraseña; redirección por rol y `returnUrl` seguro.
- [x] Admin: Usuarios (tabla paginada, filtros, crear/editar, activar/desactivar, enlace de restablecimiento), Roles y permisos (matriz 44 × 4), Auditoría (filtros y detalle antes/después).
- [x] Inicio del personal (accesos), inicio del portal (aviso de perfil incompleto), páginas 403/404 y vistas "Próximamente" para los módulos de etapas futuras.
- [x] Revisión con `impeccable` (crítica + detector) y correcciones: mensajes de obligatoriedad, tablas a todo el ancho, botones sin forma de píldora, entidades legibles en auditoría, aviso sin borde lateral, selección/caret/scrollbar con la paleta.

### Terminado cuando
- [x] Un CLIENTE y un OPERADOR inician sesión y ven layouts y menús distintos; la sesión sobrevive a una recarga y a la expiración del access token (refresh).
- [x] Recorrido automatizado con Edge headless (14 verificaciones: login, registro, menús por rol, 403, portal, móvil sin scroll lateral, logout) en verde.
- [x] 23 pruebas unitarias (Vitest) en verde; build de producción sin errores (inicial ≈ 165 kB transferidos).
- [x] `graphify update .` (incluye el código TypeScript); `CLAUDE.md` §0 y §12 actualizados.

---

## Etapa 4 — Flota (PRD-03) ✅ (2026-10-08)
- [x] Catálogos: marcas, modelos, categorías (HU-03-01), sin borrado.
- [x] `VehicleService` + controller: listar con filtros, detalle, crear, editar con `version`, baja lógica, reactivar (HU-03-02, 03-03, 03-07, 03-08). Kilometraje solo baja con ADMINISTRADOR.
- [x] `VehicleStatusService.changeStatus(...)` centralizado (historial + auditoría + evento `VehicleStatusChangedEvent`; la difusión por WebSocket se conecta en la etapa 6).
- [x] Cambio manual de estado e historial (HU-03-05, 03-06) con bloqueo de fila.
- [x] `StorageService` local + imágenes (HU-03-04) validadas por contenido, máximo 10, servidas en `/uploads/**`.
- [x] Catálogo de alquiler `rental-catalog` con RN-03-07 y `RentalCatalogCache` en Redis (60 s, invalidación por versión tras el commit) (HU-03-09).
- [x] Frontend: tabla de vehículos, Registrar (Fig. 14), Editar (Fig. 15), Estado (Fig. 19), detalle con fotos e historial, catálogos, Alquilar vehículo (Fig. 10) y detalle del catálogo.
- [x] Casos de prueba de PRD-03 §11 + catálogos, imágenes, caché y permisos (`VehicleFleetIT`, 16 pruebas). Backend: 115 pruebas; frontend: 26.
- [x] Recorrido en navegador (admin, operador, cliente, móvil) y detector de `impeccable`; correcciones: placa/VIN en mayúsculas al escribir, mensajes de formato específicos, categorías visibles para el portal, frase de confirmación de estado, filtros a todo el ancho en móvil.
- [x] **Terminado**: un admin registra un vehículo con foto, lo pone en mantenimiento y desaparece del catálogo del cliente; el cliente ve el catálogo sin placas ni datos sensibles. `graphify update .` + PRD-03, `CLAUDE.md` (§2.2, §4, §6, §9) y `docs/design-system.md` actualizados.

---

## Etapa 5 — Clientes (PRD-02) ✅ (2026-10-08)
- [x] Consulta agregada de morosidad (`InvoiceBalance` + `ClientDelinquencyService`) en una sola query por página.
- [x] `ClientService`: listar con búsqueda y filtros, ficha, crear, editar, cambiar estado (HU-02-01 a 02-05).
- [x] `ClientEligibilityService` (RN-02-04), usado luego por contratos.
- [x] "Mi perfil" del cliente (HU-02-06) y `profileComplete` en `/auth/me`.
- [x] Frontend: Tabla Clientes (Fig. 16), ficha con pestañas, formulario, Mi perfil.
- [x] Casos de prueba de PRD-02 §11.
- [x] **Terminado**: Jorge Salas (seed) aparece como `MOROSO`; los demás `AL_DIA`. `graphify update .` + PRD-02.

---

## Etapa 6 — Infraestructura de eventos y notificaciones (PRD-09 parte 1) ✅ (2026-10-08)
**Objetivo**: dejar listo el canal en tiempo real y el sistema de alertas que usan las etapas 7–11.

### Tareas
- [x] `websocket/WebSocketConfig` (`/ws`, `/app`, `/topic`, `/queue`, `/user`, heartbeats).
- [x] `StompAuthChannelInterceptor`: JWT en `CONNECT`, permiso por destino en `SUBSCRIBE` (`CLAUDE.md` §8.2).
- [x] `RealtimePublisher` → Redis Pub/Sub `fleetsync:events:realtime` → `RealtimeRedisListener` → `SimpMessagingTemplate` (topics y `convertAndSendToUser`).
- [x] Eventos de dominio publicados con `@TransactionalEventListener(AFTER_COMMIT)`; conectar `VehicleStatusChangedEvent` de la etapa 4 a `/topic/fleet.status`.
- [x] `AlertService.raise(...)` idempotente + enrutamiento por rol (PRD-09 §6.1) + `alert_notification` IN_APP + publicación en `/user/queue/notifications`.
- [x] API de alertas y de `/me/notifications` (PRD-09 §9) + autorresolución (RN-09-04) como mecanismo reutilizable.
- [x] Endpoint dev `POST /admin/jobs/{jobName}/run`.
- [x] Frontend: `RealtimeService` (`@stomp/rx-stomp`, reconexión), `NotificationBellComponent` en ambos layouts, bandeja `/alertas`.
- [x] Pruebas: CONNECT sin token rechazado, SUBSCRIBE sin permiso rechazado, notificación solo después del commit, notificación ajena → 404.
- [x] **Terminado**: crear una alerta de prueba la hace aparecer en la campana del usuario correcto sin recargar. `graphify update .` + `CLAUDE.md` §8/§9 si algo cambió.

---

## Etapa 7 — Monitoreo en tiempo real (PRD-04) ✅ (2026-10-08)
- [x] `TelemetryController` (`X-Device-Key`, comparación en tiempo constante, rate limit por dispositivo) + lote.
- [x] `TelemetryService.ingest(...)` (HU-04-02), `PositionCacheService` (Redis), throttling 1 evento/s por vehículo.
- [x] Snapshot `GET /tracking/positions` y ruta histórica.
- [x] `GpsSimulatorJob` (solo `dev`) y `TelemetryPurgeJob`.
- [x] Frontend: `/monitoreo` con Leaflet, marcadores rotados, lista sincronizada, indicador "Sin señal", estado de conexión; recorrido en el detalle del vehículo.
- [x] Casos de prueba de PRD-04 §12.
- [x] **Terminado**: con el simulador activo, los 3 vehículos alquilados del seed se mueven en el mapa; un cambio de estado se refleja al instante. `graphify update .` + PRD-04.

---

## Etapa 8 — Contratos y facturación (PRD-06 + PRD-08) ✅ (2026-10-08)
**Objetivo**: el núcleo del negocio. Se implementan juntos porque la entrega y la devolución emiten facturas en la misma transacción.

### 8.1 Solicitudes y aprobación
- [x] `ContractService`: cotización, solicitud del cliente, creación por personal, aprobación (`approved_at`/`approved_by`), rechazo, cancelación de pendiente (HU-06-01 a 06-03, 06-06 parcial).
- [x] Lock pesimista del vehículo y RN-06-03; correlativo `CTR-` (RN-06-05).
- [x] Alertas `SOLICITUD_NUEVA/APROBADA/RECHAZADA` vía `AlertService`.
- [x] Prueba de concurrencia: 2 solicitudes simultáneas → 1 éxito.

### 8.2 Facturas y pagos
- [x] `InvoiceService`: cálculo de IGV y líneas (RN-08-05), series y correlativos, factura inicial, periódica, de cierre y manual, anulación.
- [x] `PaymentService`: registro con lock de factura, recálculo de estado (RN-08-06), anulación.
- [x] `InvoiceBalanceProjection`, listados de facturas/CxC y pagos, resumen.
- [x] Autorresolución de alertas `FACTURA_*` al pagar o anular.

### 8.3 Entrega y devolución
- [x] Acta de entrega → `ACTIVO`, vehículo `ALQUILADO`, factura inicial (HU-06-04).
- [x] Acta de devolución / terminación anticipada → cargos RN-06-08, factura de cierre, vehículo `DISPONIBLE` o `MANTENIMIENTO` (HU-06-05, 06-06).
- [x] PDF del contrato (HU-06-11).

### 8.4 Jobs
- [x] `ContractLifecycleJob` (vencidos, solicitudes expiradas con `SOLICITUD_EXPIRADA`, por vencer).
- [x] `PeriodicInvoiceJob` y `InvoiceOverdueJob` con alertas.

### 8.5 Frontend
- [x] Staff: Alquileres (Fig. 17) con pestaña de solicitudes, wizard de nuevo contrato, detalle con acciones, diálogos de actas con resumen de cargos.
- [x] Facturación: Facturas/CxC, detalle, Registrar pago (Fig. 18), Pagos.
- [x] Portal: solicitar alquiler, Inicio cliente (Fig. 9), Mis autos + modal (Fig. 11–12), Mis facturas.

### Terminado cuando
- [x] Recorrido completo de demo: Carlos solicita → operador aprueba → entrega → factura emitida → Finanzas registra pago → devolución con km extra → factura de cierre → contrato `COMPLETADO`.
- [x] Casos de PRD-06 §12 y PRD-08 §12 pasan (incluye los valores del seed).
- [x] `graphify update .` + PRD-06/08 y PRD-09 §7 actualizados.

---

## Etapa 9 — Mantenimiento y jobs de vencimientos (PRD-05 + PRD-09 parte 2) ✅ (2026-10-08)
- [x] `MaintenanceService`: programar, editar, iniciar, completar, cancelar con sincronización del estado del vehículo (HU-05-01 a 05-05).
- [x] `MaintenanceReminderJob` y `DocumentExpiryJob` (SOAT, revisión técnica, seguro, licencias).
- [x] Autorresolución de `MANTENIMIENTO_PROGRAMADO`.
- [x] Frontend: `/flota/mantenimientos` (tabla + calendario), historial en el detalle del vehículo.
- [x] Casos de prueba de PRD-05 §11 y PRD-09 §12.
- [x] **Terminado**: iniciar el mantenimiento de HLX-900 lo pone en `MANTENIMIENTO` en el mapa; completarlo lo libera. `graphify update .` + PRD-05/09.

---

## Etapa 10 — SLA (PRD-07) ✅ (2026-10-09)
- [x] Gestión de SLA por contrato y mediciones manuales.
- [x] `SlaMeasurementJob` (disponibilidad desde `vehicle_status_history`, mantenimiento a tiempo).
- [x] Alerta `SLA_INCUMPLIDO` y descuento en la siguiente factura (RN-08-09, RN-07-05). Columna nueva aprobada `sla_compliance_record.penalty_invoice_id`.
- [x] Frontend: panel SLA en el detalle del contrato (la vista no usa pestañas), vista `/sla`, resumen en el modal del portal.
- [x] Casos de prueba de PRD-07 §11.
- [x] **Terminado**: un incumplimiento genera alerta y la siguiente factura periódica incluye el `DESCUENTO`. `graphify update .` + PRD-07.

---

## Etapa 11 — Dashboard y reportes (PRD-10) ✅ (2026-10-09)
- [x] `DashboardService` con caché Redis e invalidación por eventos; publicación de `KPIS_CHANGED` en `/topic/dashboard.kpis`.
- [x] `KpiSnapshotJob` (diario, semanal, mensual) + seed de 90 días sintéticos en `dev`.
- [x] Reportes de ocupación, ingresos y morosos + exportación CSV.
- [x] Frontend: Dashboard (Fig. 13) en vivo, `/reportes/*` con gráficos (Chart.js; skill `dataviz` no disponible, se siguió `ui-ux-pro-max` dominio chart), selector de rango.
- [x] Casos de prueba de PRD-10 §11.
- [x] **Terminado**: registrar un pago actualiza "Ingresos del mes" en el dashboard abierto en otra pestaña en < 5 s. `graphify update .` + PRD-10.

---

## Etapa 12 — Cierre y endurecimiento ✅ (2026-10-09)
- [x] Revisión de seguridad: endpoints públicos, autorización por recurso, logs, archivos, CORS/WS (ver `docs/REVISION-CIERRE.md`). Agregados: primer administrador por variables, cabeceras y CSP en nginx.
- [x] Revisión de calidad dirigida y corrección de hallazgos (orden de líneas de factura, código muerto). No se hizo una revisión exhaustiva por módulo.
- [x] Pruebas end-to-end con Playwright (`frontend/e2e`) para CLIENTE, OPERADOR y FINANZAS, en verde contra dev y contra Docker.
- [x] Revisión visual con `impeccable` y tablet (768 px) en 19 vistas; corregido el número de contrato que se partía.
- [x] Perfil `prod`: `JPA_DDL_AUTO=validate`, Swagger deshabilitado, sin simulador ni datos demo (verificado arrancando la imagen sobre la BD de dev).
- [x] Dockerfiles de backend y frontend (nginx) y servicios en `docker-compose` (`--profile app`).
- [x] Guion de demo (`docs/GUION-DEMO.md`) y `README.md` del repositorio.
- [x] Repaso final de PRDs vs. implementación (`docs/prd/README.md` §8).
- [x] `graphify update .` (AST). La extracción semántica de la documentación (`/graphify . --update`, con costo) queda a decisión del equipo.

---

## Riesgos y mitigaciones
| Riesgo | Mitigación |
|---|---|
| Compatibilidad de librerías con Spring Boot 4 (springdoc, Testcontainers, Jackson 3) | Resuelto en la etapa 0 (Boot 4.0.8, springdoc 3.0.3, Testcontainers 2). Pendiente: `jjwt-jackson` usa Jackson 2; evaluar en la etapa 2 |
| `ddl-auto=update` no elimina ni renombra columnas | Si cambia una entidad ya creada, recrear la BD de dev (`docker compose down -v`) y dejarlo anotado |
| Etapa 8 es grande | Dividida en 4 sub-entregas con pruebas propias; priorizar 8.1 → 8.2 → 8.3 |
| Integración frontend/backend en paralelo | Swagger como contrato; no inventar campos (`CLAUDE.md` §12.1) |
| Reglas de dinero mal redondeadas | Pruebas con los valores exactos del seed (PRD-08 §12) |
