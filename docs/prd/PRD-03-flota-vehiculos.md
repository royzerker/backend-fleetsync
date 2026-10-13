# PRD-03 — Flota: catálogos, vehículos, imágenes y estados

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Must |
| Depende de | PRD-01 |
| Tablas | `vehicle_brand`, `vehicle_model`, `vehicle_category`, `vehicle`, `vehicle_image`, `vehicle_status_history` |
| Mockups | Fig. 10 Alquilar vehículo, Fig. 14 Registrar auto, Fig. 15 Actualizar auto, Fig. 19 Actualizar estado del auto |

## 1. Resumen y problema
El inventario de unidades vive en hojas de cálculo y nadie sabe con certeza qué vehículo está disponible, alquilado o en taller. Este módulo es el registro maestro de la flota: datos técnicos, tarifa, documentos (SOAT, revisión técnica, seguro), fotos, estado operativo y su historial.

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Estado operativo confiable | 100 % de cambios de estado con registro en `vehicle_status_history` |
| Catálogo correcto para clientes | 0 vehículos no disponibles o reservados visibles en el catálogo |
| Documentos al día | Alertas generadas `DOCUMENT_EXPIRY_ALERT_DAYS` antes del vencimiento (PRD-09) |

## 3. Alcance
**Incluye**: CRUD de marcas, modelos y categorías; registro, edición y baja lógica de vehículos; galería de imágenes; cambio manual de estado con motivo; historial de estados; catálogo de alquiler para clientes.
**Fuera de alcance**: gestión de multas/papeletas, compra/venta de unidades, control de combustible por ticket.

## 4. Actores y permisos
| Actor | Permisos |
|---|---|
| ADMINISTRADOR | todos los de flota (`vehicle_catalog.*`, `vehicle.*`, `rental.browse`) |
| OPERADOR | `vehicle_catalog.read`, `vehicle.read`, `vehicle.update`, `vehicle.change_status`, `rental.browse` |
| FINANZAS | `vehicle_catalog.read`, `vehicle.read` |
| CLIENTE | `rental.browse` |

## 5. Historias de usuario

### HU-03-01 Gestionar catálogos
- Marcas: nombre único (sin distinguir mayúsculas; se guarda con capitalización ingresada).
- Modelos: pertenecen a una marca; nombre único por marca.
- Categorías: `code` único en MAYÚSCULAS (`SEDAN`, `SUV`...), nombre y descripción.
- No se puede eliminar una marca con modelos, ni un modelo o categoría con vehículos (409 `IN_USE`). Solo se crean y editan.

### HU-03-02 Registrar vehículo (Fig. 14)
- Campos obligatorios: placa, modelo (filtrado por marca), categoría, año, tarifa diaria. Opcionales: VIN, color, combustible, transmisión, asientos, kilometraje, ID de dispositivo GPS, póliza y vencimientos (seguro, SOAT, revisión técnica).
- Estado inicial: `DISPONIBLE` (por defecto), `MANTENIMIENTO` o `FUERA_DE_SERVICIO`. Nunca `ALQUILADO` (RN-03-04).
- Se registra la primera fila de `vehicle_status_history` (`previous_status = null`).
- Unicidad: placa, VIN y GPS → 409 `PLATE_ALREADY_EXISTS` / `VIN_ALREADY_EXISTS` / `GPS_DEVICE_ALREADY_ASSIGNED`.

### HU-03-03 Editar vehículo (Fig. 15)
- La placa no es editable. El estado **no** se edita aquí (usa HU-03-05).
- Cambiar la tarifa diaria no afecta contratos existentes (snapshot, PRD-06) y se audita.
- Concurrencia optimista con `version`: si otro usuario lo modificó, 409 `CONCURRENT_MODIFICATION`; el frontend ofrece recargar.

### HU-03-04 Imágenes del vehículo
- Subir imágenes JPG/PNG/WebP de hasta `UPLOAD_MAX_FILE_SIZE` (multipart). Se guardan mediante un `StorageService` (implementación local en `UPLOAD_DIR`) y se registra `image_url`.
- Marcar una como principal (solo una con `is_primary = true` por vehículo), reordenar (`sort_order`), eliminar.
- El catálogo muestra la imagen principal o un placeholder.

### HU-03-05 Cambiar estado operativo (Fig. 19)
- Muestra vehículo, estado actual y botones de estado; motivo obligatorio (máx. 255).
- Transiciones manuales permitidas: entre `DISPONIBLE`, `MANTENIMIENTO` y `FUERA_DE_SERVICIO`. El botón `ALQUILADO` se muestra deshabilitado con tooltip "Se asigna al entregar un contrato".
- Si el vehículo tiene una solicitud `PENDIENTE`, no puede pasar a `MANTENIMIENTO`/`FUERA_DE_SERVICIO` (422 `VEHICLE_HAS_PENDING_CONTRACT`).
- Registra `vehicle_status_history` con el usuario autenticado y publica `VehicleStatusChangedEvent` (PRD-04).

### HU-03-06 Historial de estados
- Línea de tiempo con estado anterior → nuevo, motivo, usuario (o "Sistema") y fecha.

### HU-03-07 Listar vehículos (vista interna)
- Filtros: `status`, `categoryId`, `brandId`, `active`, `q` (placa, marca o modelo). Columnas: placa, marca/modelo/año, categoría, estado, tarifa, km, próximo vencimiento de documentos.
- Indicador visual si algún documento vence en ≤ `DOCUMENT_EXPIRY_ALERT_DAYS` días o ya venció.

### HU-03-08 Baja lógica
- `is_active = false`. Solo si el estado no es `ALQUILADO` y no tiene contratos `PENDIENTE`/`ACTIVO`/`VENCIDO` (422 `VEHICLE_IN_USE`). Se conserva todo el historial. Se puede reactivar.

### HU-03-09 Catálogo de alquiler (Fig. 10)
Como cliente quiero ver los vehículos que puedo alquilar.
- Tarjetas con foto principal, marca y modelo, año, categoría, transmisión, combustible, asientos y "S/ X / día". Botón "Alquilar" (lleva a PRD-06).
- Filtros: categoría, transmisión, rango de precio. Orden por precio.
- Respuesta reducida: **sin** placa completa, VIN, GPS, ubicación ni datos de seguros.

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-03-01 | Placa: formato peruano `^[A-Z0-9]{3}-[0-9]{3}$`, se normaliza a mayúsculas. |
| RN-03-02 | Año entre 1990 y año actual + 1. Tarifa > 0 (escala 2). Asientos 1–60. Kilometraje ≥ 0 y no puede disminuir al editar (solo ADMINISTRADOR puede corregirlo hacia abajo, con auditoría). |
| RN-03-03 | VIN: 17 caracteres alfanuméricos sin I, O, Q (opcional). |
| RN-03-04 | `ALQUILADO` solo lo asigna PRD-06 al registrar el acta de entrega, y lo retira al registrar la devolución. |
| RN-03-05 | `MANTENIMIENTO` también lo asigna/retira PRD-05 al iniciar/completar un mantenimiento. |
| RN-03-06 | Todo cambio de estado (manual o automático) escribe `vehicle_status_history`; los automáticos tienen `changed_by_user_id = null` salvo que los dispare un usuario (entrega, devolución, mantenimiento). |
| RN-03-07 | Disponible para catálogo ⇔ `is_active = true` ∧ `status = DISPONIBLE` ∧ sin contrato `PENDIENTE` ∧ SOAT y revisión técnica no vencidos (si están registrados). |
| RN-03-08 | `current_latitude/longitude/last_location_at` solo se actualizan desde PRD-04; no son editables por API. |

## 7. Modelo de datos
Tablas según `modelo_logico.sql` con PK UUID.
Enums: `VehicleStatus { DISPONIBLE, ALQUILADO, MANTENIMIENTO, FUERA_DE_SERVICIO }`, `FuelType { GASOLINA, DIESEL, GLP, GNV, HIBRIDO, ELECTRICO }`, `Transmission { MANUAL, AUTOMATICA }`.
`vehicle` usa `@Version`. `vehicle_image` y `vehicle_status_history` se consultan por repositorio propio (sin colecciones bidireccionales en `Vehicle`).
Un único `VehicleStatusService.changeStatus(vehicle, newStatus, reason, user)` centraliza el cambio + historial + evento; lo usan PRD-03, 05 y 06.

## 8. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/vehicle-brands` | `vehicle_catalog.read` | Con sus modelos (`?includeModels=true`) |
| `POST /api/v1/vehicle-brands` · `PUT /{id}` | `vehicle_catalog.manage` | |
| `GET /api/v1/vehicle-models?brandId=` | `vehicle_catalog.read` | |
| `POST /api/v1/vehicle-models` · `PUT /{id}` | `vehicle_catalog.manage` | |
| `GET /api/v1/vehicle-categories` | `vehicle_catalog.read` o `rental.browse` | El portal la usa para filtrar el catálogo |
| `POST /api/v1/vehicle-categories` · `PUT /{id}` | `vehicle_catalog.manage` | |
| `GET /api/v1/vehicles` | `vehicle.read` | HU-03-07 |
| `GET /api/v1/vehicles/{id}` | `vehicle.read` | Detalle completo |
| `POST /api/v1/vehicles` | `vehicle.create` | HU-03-02 |
| `PUT /api/v1/vehicles/{id}` | `vehicle.update` | HU-03-03 (incluye `version`) |
| `DELETE /api/v1/vehicles/{id}` | `vehicle.delete` | HU-03-08 baja lógica |
| `PATCH /api/v1/vehicles/{id}/active` | `vehicle.delete` | Reactivar |
| `POST /api/v1/vehicles/{id}/status` | `vehicle.change_status` | HU-03-05. Body `{ "status": "MANTENIMIENTO", "reason": "..." }` |
| `GET /api/v1/vehicles/{id}/status-history` | `vehicle.read` | HU-03-06 |
| `GET /api/v1/vehicles/{id}/images` | `vehicle.read` | |
| `POST /api/v1/vehicles/{id}/images` | `vehicle.update` | multipart `file` |
| `PATCH /api/v1/vehicles/{id}/images/{imageId}` | `vehicle.update` | `isPrimary`, `sortOrder` |
| `DELETE /api/v1/vehicles/{id}/images/{imageId}` | `vehicle.update` | |
| `GET /api/v1/rental-catalog/vehicles` | `rental.browse` | HU-03-09 |
| `GET /api/v1/rental-catalog/vehicles/{id}` | `rental.browse` | Detalle público + galería |

## 9. Frontend
| Pantalla | Ruta |
|---|---|
| Vehículos (tabla) | `/flota/vehiculos` |
| Registrar auto (Fig. 14) | `/flota/vehiculos/nuevo` — selector Marca → Modelo dependiente |
| Actualizar auto (Fig. 15) | `/flota/vehiculos/:id/editar` — placa en solo lectura; sección de fotos |
| Detalle | `/flota/vehiculos/:id` — datos, documentos, historial de estados, mantenimientos, contratos |
| Actualizar estado (Fig. 19) | `/flota/vehiculos/:id/estado` (o diálogo) |
| Catálogos | `/admin/catalogos` — pestañas Marcas, Modelos, Categorías |
| Alquilar vehículo (Fig. 10) | `/portal/catalogo` |

Badges de estado consistentes en toda la app: DISPONIBLE verde, ALQUILADO ámbar, MANTENIMIENTO azul, FUERA_DE_SERVICIO gris/rojo.

## 10. Requisitos no funcionales
- Imágenes: validar tipo real del archivo (magic bytes), no solo la extensión; nombres de archivo generados (UUID), nunca el nombre original.
- El catálogo de alquiler se cachea en Redis 60 s y se invalida al cambiar estado, tarifa o al crear/cancelar una solicitud.

## 11. Casos de prueba mínimos
1. Crear vehículo con placa duplicada → 409.
2. Cambio manual `DISPONIBLE → ALQUILADO` → 422.
3. Cambio de estado escribe historial con usuario y motivo.
4. Vehículo con solicitud `PENDIENTE` no aparece en el catálogo.
5. Vehículo con SOAT vencido no aparece en el catálogo.
6. Editar con `version` desactualizada → 409.
7. CLIENTE en `GET /vehicles` → 403; en `GET /rental-catalog/vehicles` → 200 sin placa ni GPS.
8. Baja lógica de vehículo `ALQUILADO` → 422.

## 12. Implementación (etapa 4, 2026-10-08)
- Backend: `VehicleCatalogService`, `VehicleService`, `VehicleStatusService` (único punto de cambio de estado: historial + auditoría + invalidación del catálogo + evento `VehicleStatusChangedEvent`), `RentalCatalogService` (con `isRentable(...)` para PRD-06), `StorageService`/`LocalStorageService` y `RentalCatalogCache`.
- Frontend: `/flota/vehiculos` (listado), `/flota/vehiculos/nuevo` y `/:id/editar` (formulario), `/flota/vehiculos/:id` (detalle con fotos e historial), diálogo de estado, `/admin/catalogos`, `/portal/catalogo` y `/portal/catalogo/:id`.
- Ajustes respecto a lo escrito arriba:
  - `GET /vehicle-categories` acepta también `rental.browse`: el portal la necesita para el filtro por categoría (las categorías no son datos sensibles).
  - Máximo 10 imágenes por vehículo (422 `IMAGE_LIMIT_REACHED`); la primera queda como principal y al borrar la principal se promueve la siguiente.
  - Las imágenes se sirven en `/uploads/**` (ruta pública de solo lectura con nombres UUID) para poder usarlas en `<img>`.
  - Caché del catálogo: en lugar de `@Cacheable`, `RentalCatalogCache` guarda JSON tipado con un número de versión en la clave; invalidar = incrementar la versión (después del commit).
  - Cambio de estado de un vehículo dado de baja: 422 `VEHICLE_INACTIVE`. Mismo estado: 422 `INVALID_STATUS_TRANSITION`.
  - El botón "Solicitar alquiler" del detalle del catálogo queda deshabilitado hasta la etapa 8 (PRD-06).
- Códigos de error: `PLATE_ALREADY_EXISTS`, `VIN_ALREADY_EXISTS`, `GPS_DEVICE_ALREADY_ASSIGNED`, `BRAND_ALREADY_EXISTS`, `MODEL_ALREADY_EXISTS`, `CATEGORY_ALREADY_EXISTS`, `CONCURRENT_MODIFICATION` (409); `INVALID_MANUFACTURE_YEAR`, `INVALID_INITIAL_STATUS`, `MILEAGE_DECREASE_NOT_ALLOWED`, `VEHICLE_IN_USE`, `VEHICLE_INACTIVE`, `VEHICLE_HAS_PENDING_CONTRACT`, `INVALID_STATUS_TRANSITION`, `IMAGE_LIMIT_REACHED`, `UNSUPPORTED_IMAGE_TYPE` (422).

## 13. Decisiones abiertas
- ¿El catálogo debe mostrar vehículos disponibles **en fechas futuras** (reserva anticipada mientras está alquilado)? Por ahora no (RN-03-07), alineado con la regla del informe "solo si está DISPONIBLE".
