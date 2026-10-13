# PRD-06 — Contratos, solicitudes y actas de entrega/devolución

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.1 — 2026-10-08 (aprobadas columnas `approved_at` / `approved_by_user_id`, D-13) |
| Prioridad | Must |
| Depende de | PRD-02, PRD-03 (y dispara PRD-08, PRD-09) |
| Tablas | `contract`, `vehicle_inspection` |
| Mockups | Fig. 9 Inicio usuario, Fig. 10 Alquilar, Fig. 11 Mis autos, Fig. 12 Modal contrato, Fig. 17 Tabla alquileres |

## 1. Resumen y problema
Los contratos se llevan en Excel: no hay control de qué vehículo está comprometido, se pierden fechas de devolución y no queda constancia del estado en que se entregó y recibió cada unidad. Este módulo gestiona el ciclo de vida completo del arrendamiento, desde la solicitud del cliente hasta la devolución, con actas de entrega/devolución que sustentan los cobros extra.

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Cero dobles reservas | 0 contratos superpuestos para un mismo vehículo (garantizado por lock + prueba de concurrencia) |
| Respuesta rápida a solicitudes | Mediana de tiempo `PENDIENTE → aprobado` < 4 h hábiles |
| Trazabilidad de entregas | 100 % de contratos `ACTIVO` con acta de `ENTREGA`; 100 % de `COMPLETADO` con acta de `DEVOLUCION` |
| Control de vencidos | Contratos vencidos detectados el mismo día (job diario) |

## 3. Alcance
**Incluye**: solicitud desde el portal, creación por el personal, aprobación/rechazo, entrega con acta, devolución con acta y cálculo de cargos extra, cancelación (solicitud o terminación anticipada), vencimiento automático, consulta por el cliente ("Mis autos"), tabla de alquileres, PDF del contrato.
**Fuera de alcance**: firma electrónica, extensión/renovación de contratos (Could, fase futura), devolución de garantía, cambio de vehículo dentro de un contrato.

## 4. Actores y permisos
| Actor | Permisos |
|---|---|
| CLIENTE | `contract.request`, `contract.read` (solo propios) |
| OPERADOR, ADMINISTRADOR | `contract.read`, `contract.create`, `contract.update`, `contract.approve`, `contract.deliver`, `contract.return`, `contract.cancel` |
| FINANZAS | `contract.read` |

## 5. Historias de usuario

### HU-06-01 Solicitar alquiler (CLIENTE)
Desde el catálogo (Fig. 10) el cliente pulsa "Alquilar".
- Formulario: fechas de inicio y fin, notas. Muestra en vivo: días, tarifa diaria, total estimado (IGV incluido).
- Validaciones: elegibilidad del cliente (RN-02-04), disponibilidad del vehículo (RN-06-03), fechas (RN-06-02).
- Resultado: contrato `PENDIENTE` con `created_by_user_id` = cuenta del cliente, `daily_rate` copiada del vehículo, `total_amount` calculado, `billing_frequency` según RN-06-06, `deposit_amount = 0`.
- Notifica a OPERADOR/ADMINISTRADOR (PRD-09) y se invalida la caché del catálogo.
- Si el perfil está incompleto (sin licencia vigente) → 422 `CLIENT_PROFILE_INCOMPLETE`; si es moroso → 422 `CLIENT_DELINQUENT`; si está bloqueado → 422 `CLIENT_BLOCKED`.

### HU-06-02 Crear contrato (personal)
- El operador elige cliente, vehículo `DISPONIBLE`, fechas, frecuencia de facturación, garantía, límite de km y tarifa por km extra.
- Se crea `PENDIENTE` y **ya aprobado** (`approved_at` y `approved_by_user_id` = el mismo usuario). Puede entregarse a continuación (HU-06-04).

### HU-06-03 Aprobar o rechazar solicitud
- Bandeja de solicitudes `PENDIENTE` ordenadas por `start_date`.
- **Aprobar**: el operador confirma o ajusta `deposit_amount`, `billing_frequency`, `mileage_limit_km`, `extra_km_rate` (no puede cambiar tarifa, vehículo ni fechas). Registra `approved_at` = ahora y `approved_by_user_id` = usuario autenticado (RN-06-12). Notifica al cliente (`SOLICITUD_APROBADA`).
- **Rechazar**: `CANCELADO` con `cancellation_reason` obligatorio y `cancelled_at`. Libera el vehículo para el catálogo. Notifica al cliente (`SOLICITUD_RECHAZADA`).
- Si el cliente se volvió moroso o bloqueado desde la solicitud, el sistema impide aprobar (422) y sugiere rechazar.

### HU-06-04 Entregar vehículo (check-out)
- Solo contratos `PENDIENTE` aprobados (`approved_at` no nulo; si no, 422 `CONTRACT_NOT_APPROVED`), con hoy ∈ [`start_date` − 1 día, `end_date`].
- Acta `ENTREGA`: km (≥ `vehicle.mileage_km`), % combustible, estado exterior e interior, daños preexistentes (bool + descripción). `inspected_by_user_id` = usuario autenticado.
- En una transacción: crea el acta, contrato → `ACTIVO`, vehículo → `ALQUILADO` (historial + evento WS), actualiza `vehicle.mileage_km`, emite la primera factura (PRD-08 `InvoiceService.issueInitialInvoice`).
- Se revalida la elegibilidad del cliente y la vigencia de SOAT/revisión técnica.

### HU-06-05 Devolver vehículo (check-in)
- Contratos `ACTIVO` o `VENCIDO`.
- Acta `DEVOLUCION`: km (≥ km de entrega), % combustible, estados, daños nuevos (bool + descripción). Además el operador puede ingresar montos de cargo por **combustible faltante** y por **daños** (S/, IGV incluido).
- `actual_return_date` = hoy (o fecha indicada entre `start_date` y hoy).
- En una transacción: crea el acta, contrato → `COMPLETADO`, vehículo → `DISPONIBLE` (o `MANTENIMIENTO` si el operador marca "requiere revisión"), actualiza km del vehículo, y emite la factura de cierre con los cargos de RN-06-08 si alguno es > 0 (PRD-08).
- Facturas periódicas futuras ya no se emiten.

### HU-06-06 Cancelar contrato
- **Cliente**: puede cancelar su propia solicitud `PENDIENTE` (con `contract.request`).
- **Personal**: puede cancelar `PENDIENTE` (sin acta) o `ACTIVO` (terminación anticipada). Para `ACTIVO` es obligatorio el acta de `DEVOLUCION` en la misma petición (mismo cuerpo que HU-06-05) y el vehículo vuelve a `DISPONIBLE`.
- `cancellation_reason` y `cancelled_at` obligatorios. Las facturas ya emitidas se mantienen (sin devoluciones de dinero en este alcance); se emite factura de cierre si hay cargos extra.

### HU-06-07 Tabla de alquileres (Fig. 17)
- Columnas: N° contrato, vehículo (marca modelo + placa), cliente, inicio, fin, estado, saldo pendiente del contrato.
- Búsqueda por cliente (nombre/documento), placa o número de contrato; filtros por estado y rango de fechas; pestaña "Solicitudes pendientes" con contador.

### HU-06-08 Detalle del contrato
- Datos generales, cliente, vehículo, montos, actas de entrega y devolución, SLA (PRD-07), facturas y pagos (PRD-08), historial de cambios de estado (auditoría).
- Acciones visibles según estado y permisos.

### HU-06-09 Mis autos y modal de contrato (CLIENTE, Fig. 11 y 12)
- "Mis autos": contratos propios `PENDIENTE` (con etiqueta "En revisión" o "Aprobado – por recoger"), `ACTIVO` y `VENCIDO`; pestaña "Historial" con `COMPLETADO` y `CANCELADO`.
- Modal: vehículo, cliente, periodo, monto total, estado, SLA (ej. "Disponibilidad ≥ 95 %"), botón "Descargar PDF del contrato".
- Un contrato de otro cliente → 404.

### HU-06-10 Inicio del cliente (Fig. 9)
- Tarjetas: vehículos activos (contratos `ACTIVO`/`VENCIDO`), próximo pago (saldo de la factura con `due_date` más cercana), contratos vigentes. Tabla de sus vehículos con vencimiento. Botón "Alquilar otro vehículo".

### HU-06-11 PDF del contrato
- `GET /contracts/{id}/pdf` genera el PDF al vuelo (OpenPDF u OpenHTMLtoPDF) con datos del contrato, cliente, vehículo, condiciones (km, garantía, frecuencia), SLA y actas si existen. No se almacena.
- `document_url` queda reservado para una copia firmada escaneada (fuera de alcance).

### HU-06-12 Vencimiento y expiración automáticos (job)
- Diario 00:10 (America/Lima): contratos `ACTIVO` con `end_date` < hoy → `VENCIDO` + alerta `CONTRATO_VENCIDO`.
- Solicitudes `PENDIENTE` con `start_date` < hoy y no entregadas → `CANCELADO` con motivo "Solicitud expirada sin entrega" + notificación al cliente.
- Alertas `CONTRATO_POR_VENCER` `CONTRACT_EXPIRY_ALERT_DAYS` días antes de `end_date` (PRD-09).

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-06-01 | Transiciones: `PENDIENTE → ACTIVO` (entrega) · `PENDIENTE → CANCELADO` (rechazo, cancelación, expiración) · `ACTIVO → COMPLETADO` (devolución) · `ACTIVO → VENCIDO` (job) · `ACTIVO → CANCELADO` (terminación anticipada con acta) · `VENCIDO → COMPLETADO` (devolución). Otras → 422 `INVALID_STATUS_TRANSITION`. |
| RN-06-02 | `start_date ≥ hoy`, `end_date ≥ start_date`, duración máxima 365 días. |
| RN-06-03 | Un vehículo admite un contrato si: `is_active`, `status = DISPONIBLE`, sin otro contrato `PENDIENTE`/`ACTIVO`/`VENCIDO`, y SOAT/revisión técnica vigentes hasta `end_date` (si están registrados). Se verifica con la fila del vehículo bloqueada (`PESSIMISTIC_WRITE`). |
| RN-06-04 | `daily_rate` = tarifa del vehículo al crear (snapshot). Días = `end_date − start_date + 1`. `total_amount = días × daily_rate` (IGV incluido). |
| RN-06-05 | `contract_number` = `CTR-<año>-<correlativo 6 dígitos>` desde la secuencia `contract_number_seq` (no reinicia por año). |
| RN-06-06 | `billing_frequency` por defecto: `UNICA` si días ≤ 30; `MENSUAL` si > 30. El personal puede elegir `SEMANAL`, `QUINCENAL`, `MENSUAL` o `UNICA`. |
| RN-06-07 | Un contrato tiene como máximo un acta `ENTREGA` y una `DEVOLUCION` (`uq_vehicle_inspection_contract_type`). km de devolución ≥ km de entrega. |
| RN-06-08 | Cargos de cierre (líneas de `invoice_item`, PRD-08): **KILOMETRAJE_EXTRA** = max(0, km recorridos − `mileage_limit_km`) × `extra_km_rate` (si ambos no son nulos) · **PENALIDAD** por retraso = días de retraso (`actual_return_date − end_date`, si > 0) × `daily_rate` · **COMBUSTIBLE** y **DANIO** = montos ingresados por el operador. |
| RN-06-09 | `created_by_user_id` = usuario autenticado (cliente en HU-06-01, personal en HU-06-02). Nunca se toma del body. |
| RN-06-10 | Las fechas, el vehículo, el cliente y la tarifa no se editan después de crear el contrato. Para cambiarlos se cancela y se crea otro. `contract.update` solo cambia `notes` (y en `PENDIENTE`, las condiciones de HU-06-03). |
| RN-06-11 | Todas las transiciones se auditan (`STATUS_CHANGE`) y usan `@Version` del contrato. |
| RN-06-12 | Aprobación: `approved_at` y `approved_by_user_id` se asignan juntos y solo una vez, en `PENDIENTE`. Un contrato `PENDIENTE` sin `approved_at` está "En revisión"; con `approved_at`, "Aprobado – por recoger". Rechazar no llena estos campos. |

## 7. Modelo de datos
`contract(id UUID, contract_number, client_id, vehicle_id, created_by_user_id, start_date, end_date, actual_return_date, daily_rate, total_amount, deposit_amount, billing_frequency, mileage_limit_km, extra_km_rate, status, cancellation_reason, cancelled_at, document_url, notes, version, created_at, updated_at)` + **columnas nuevas aprobadas (D-13)**: `approved_at timestamptz NULL`, `approved_by_user_id UUID NULL FK → user_account(id)` (`@ManyToOne(fetch = LAZY)`, `fk_contract_approved_by`).
`vehicle_inspection(id UUID, contract_id, inspection_type, mileage_km, fuel_level_pct, exterior_condition, interior_condition, damages_found, damages_description, inspected_by_user_id, inspected_at)`.
Enums: `ContractStatus { PENDIENTE, ACTIVO, VENCIDO, COMPLETADO, CANCELADO }`, `BillingFrequency { UNICA, SEMANAL, QUINCENAL, MENSUAL }`, `InspectionType { ENTREGA, DEVOLUCION }`.
Proyección `ActiveContractDetailProjection` reemplaza la vista `v_active_contract_detail` (incluye `daysRemaining`).

## 8. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/contracts` | `contract.read` | HU-06-07. Params `q`, `status`, `clientId`, `vehicleId`, `from`, `to`, `pendingApproval`. CLIENTE: filtrado automático a los suyos |
| `GET /api/v1/contracts/{id}` | `contract.read` | HU-06-08 / modal (recurso propio para CLIENTE) |
| `POST /api/v1/contracts/quote` | `contract.request` o `contract.create` | Calcula días y total sin crear nada |
| `POST /api/v1/contracts/requests` | `contract.request` | HU-06-01. Body `{ vehicleId, startDate, endDate, notes }` |
| `POST /api/v1/contracts` | `contract.create` | HU-06-02 |
| `PATCH /api/v1/contracts/{id}` | `contract.update` | Notas / condiciones en `PENDIENTE` |
| `POST /api/v1/contracts/{id}/approve` | `contract.approve` | HU-06-03 |
| `POST /api/v1/contracts/{id}/reject` | `contract.approve` | HU-06-03. Body `{ reason }` |
| `POST /api/v1/contracts/{id}/deliver` | `contract.deliver` | HU-06-04. Body = acta |
| `POST /api/v1/contracts/{id}/return` | `contract.return` | HU-06-05. Body = acta + `fuelCharge`, `damageCharge`, `actualReturnDate`, `sendToMaintenance` |
| `POST /api/v1/contracts/{id}/cancel` | `contract.cancel` o `contract.request` (solo propio `PENDIENTE`) | HU-06-06 |
| `GET /api/v1/contracts/{id}/inspections` | `contract.read` | Actas |
| `GET /api/v1/contracts/{id}/pdf` | `contract.read` | HU-06-11 (`application/pdf`) |
| `POST /api/v1/contracts/{id}/return/preview` | `contract.return` o `contract.cancel` | Cargos que generaría la devolución, sin efectos |
| `GET /api/v1/contracts/{id}/invoices` | `invoice.read` | Facturas del contrato (PRD-08) |
| `GET /api/v1/me/dashboard` | autenticado (CLIENTE) | HU-06-10 |

Errores de negocio: `VEHICLE_NOT_AVAILABLE` (409), `CLIENT_DELINQUENT`, `CLIENT_BLOCKED`, `CLIENT_PROFILE_INCOMPLETE`, `VEHICLE_DOCUMENTS_EXPIRED`, `DELIVERY_OUT_OF_WINDOW`, `INVALID_STATUS_TRANSITION`, `CONTRACT_NOT_APPROVED` (422).

## 9. Eventos
- Solicitud creada → alerta `SOLICITUD_NUEVA` (OPERADOR/ADMINISTRADOR).
- Aprobada / rechazada / expirada → alertas `SOLICITUD_APROBADA` / `SOLICITUD_RECHAZADA` / `SOLICITUD_EXPIRADA` al cliente (PRD-09).
- Entrega / devolución → `VehicleStatusChangedEvent` (PRD-04) y emisión de facturas (PRD-08).

## 10. Frontend
| Pantalla | Ruta |
|---|---|
| Alquileres (Fig. 17) | `/contratos` (pestañas Todos / Solicitudes pendientes) |
| Nuevo contrato (personal) | `/contratos/nuevo` — wizard: cliente → vehículo → fechas y condiciones → resumen |
| Detalle | `/contratos/:id` — acciones Aprobar, Rechazar, Entregar, Devolver, Cancelar según estado |
| Acta de entrega / devolución | diálogo con resumen de cargos calculados antes de confirmar |
| Solicitar alquiler (cliente) | `/portal/catalogo/:vehicleId/solicitar` |
| Inicio cliente (Fig. 9) | `/portal` |
| Mis autos + modal (Fig. 11, 12) | `/portal/mis-autos` |

## 11. Requisitos no funcionales
- Creación de contrato y entrega en una sola transacción con lock del vehículo; prueba de concurrencia con 2 hilos solicitando el mismo vehículo → solo 1 éxito.
- `POST /contracts/quote` sin efectos secundarios (idempotente).

## 12. Casos de prueba mínimos
1. Dos solicitudes simultáneas del mismo vehículo → una 201, otra 409.
2. Cliente moroso solicita → 422 `CLIENT_DELINQUENT`.
3. Entrega crea acta, cambia contrato a `ACTIVO`, vehículo a `ALQUILADO` y emite factura inicial.
4. Devolución con 300 km sobre el límite y `extra_km_rate` 0.50 → ítem `KILOMETRAJE_EXTRA` de S/ 150.00.
5. Devolución 2 días tarde con tarifa 60 → ítem `PENALIDAD` de S/ 120.00.
6. Job: contrato `ACTIVO` con `end_date` ayer → `VENCIDO` + alerta; ejecutar el job dos veces no duplica la alerta.
7. Job: solicitud `PENDIENTE` con `start_date` ayer → `CANCELADO`.
8. CLIENTE pide contrato de otro cliente → 404.
9. Cancelar `ACTIVO` sin acta → 400.
10. Total: 01/08/2026 – 28/09/2026 a S/ 60 → 59 días, S/ 3 540.00.

## 13. Implementación (etapa 8, 2026-10-08)
- Backend: `ContractService` (+ `ContractController`, `ClientDashboardController`), `ContractPdfRenderer` (OpenPDF 2.0.4), `ContractLifecycleJob` (`ManualJob` `contract-lifecycle`), `ClientScope` (CLIENTE solo ve lo suyo; 404 si es ajeno).
- Frontend: `/contratos` (pestañas Todos / Solicitudes pendientes con contador), `/contratos/nuevo` (asistente cliente → vehículo → condiciones → resumen con cotización en vivo), `/contratos/:id` (acciones según estado y permisos, diálogos de aprobación y de actas con vista previa de cargos, PDF), `/portal/catalogo/:id/solicitar`, `/portal` (Fig. 9), `/portal/mis-autos` con modal (Fig. 11–12).
- Ajustes respecto a lo escrito arriba:
  - Nuevo `POST /contracts/{id}/return/preview` (mismo cuerpo que `return`) para mostrar los cargos antes de confirmar.
  - Cancelar un `ACTIVO` sin `returnInspection` → 400 `RETURN_INSPECTION_REQUIRED`. Un `VENCIDO` no se cancela (se devuelve).
  - Otros códigos: `INVALID_CONTRACT_DATES`, `VEHICLE_DOCUMENTS_EXPIRED`, `INVALID_MILEAGE`, `INVALID_RETURN_DATE`, `CONDITIONS_LOCKED` (422).
  - Las alertas `CONTRATO_*` y `SOLICITUD_EXPIRADA` usan como `trigger_date` la fecha de fin/inicio del contrato (idempotencia natural del job).
  - El número de contrato toma el año actual y la secuencia global (`CTR-2026-001100`…).
  - La línea de la factura de alquiler es una sola por periodo (cantidad 1, importe del periodo), como en el seed; así `subtotal` coincide con `total / 1.18` (PRD-08 caso 1).
  - Los indicadores opcionales del acta (`damagesFound`, `sendToMaintenance`) aceptan ausencia (Jackson 3 rechaza `null` en primitivos).
  - Descuentos SLA en facturas quedan para la etapa 10 (PRD-07).
- Pruebas: `ContractBillingIT` (casos 1–10 de §12, concurrencia con 2 hilos, PDF) y `BillingCalculatorTest`.

## 14. Decisiones abiertas
- ~~Registro de la aprobación~~ → resuelto con D-13 (columnas `approved_at`, `approved_by_user_id`).
- Extensión de contratos (ampliar `end_date`): fuera de alcance por ahora.
