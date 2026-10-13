# PRD-04 — Monitoreo GPS en tiempo real (WebSocket + Redis)

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Must |
| Depende de | PRD-01, PRD-03 |
| Tablas | `vehicle_telemetry`, `vehicle` (`current_latitude`, `current_longitude`, `last_location_at`, `mileage_km`) |
| Mockups | Monitoreo de Flota y Detalle del vehículo (Fig. 4, sin wireframe propio) |

## 1. Resumen y problema
Los operadores no saben dónde están las unidades alquiladas; dependen de llamar por WhatsApp. FleetSync recibe la telemetría GPS de cada vehículo, guarda el histórico y empuja la posición al mapa del frontend en tiempo casi real por WebSocket (STOMP), sin que el navegador tenga que consultar toda la flota.

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Latencia baja | p95 < 2 s desde que llega la telemetría hasta que el marcador se mueve en el mapa |
| Ingesta estable | ≥ 50 mensajes/s sostenidos en una instancia sin errores |
| Mapa siempre coherente | Al (re)conectar, el mapa muestra la última posición de todos los vehículos en < 1 s |

## 3. Alcance
**Incluye**: endpoint de ingesta HTTP autenticado por API key, simulador de GPS (perfil dev), persistencia de telemetría, última posición en `vehicle` y en Redis, difusión por WebSocket, mapa de flota, lista sincronizada, recorrido histórico de un vehículo, purga de telemetría antigua.
**Fuera de alcance**: MQTT (el informe lo menciona como alternativa; queda para una fase futura), geocercas, detección de excesos de velocidad, compartir la ubicación con el CLIENTE.

## 4. Actores y permisos
| Actor | Acceso |
|---|---|
| Dispositivo GPS / simulador | `POST /api/v1/tracking/telemetry` con `X-Device-Key` |
| ADMINISTRADOR, OPERADOR | `tracking.read` (REST y suscripción a `/topic/fleet.*`) |
| FINANZAS, CLIENTE | Sin acceso |

## 5. Historias de usuario

### HU-04-01 Ingesta de telemetría
Como dispositivo GPS quiero enviar mi posición periódicamente.
- `POST /api/v1/tracking/telemetry` con cabecera `X-Device-Key: <TRACKING_DEVICE_API_KEY>` y body:
  ```json
  { "gpsDeviceId": "IMEI-356938035643809", "latitude": -12.046374, "longitude": -77.042793,
    "speedKmh": 42.5, "headingDeg": 180, "odometerKm": 18523, "fuelLevelPct": 64,
    "engineOn": true, "recordedAt": "2026-10-08T15:04:05Z" }
  ```
- El vehículo se identifica por `gps_device_id` (no por un ID enviado en la URL). Dispositivo desconocido o vehículo inactivo → 404 `DEVICE_NOT_REGISTERED`.
- API key incorrecta o ausente → 401. Exceso de `TRACKING_RATE_LIMIT_PER_MINUTE` por dispositivo → 429.
- Respuesta 202 sin cuerpo.
- Se admite lote: `POST /api/v1/tracking/telemetry/batch` con hasta 100 lecturas (dispositivos que estuvieron sin señal).

### HU-04-02 Procesamiento de una lectura
Al recibir una lectura válida, en una transacción:
1. Insertar en `vehicle_telemetry` (`received_at` = ahora).
2. Si `recordedAt` es más reciente que `vehicle.last_location_at`: actualizar `current_latitude`, `current_longitude`, `last_location_at`; si `odometerKm` > `vehicle.mileage_km`, actualizar `mileage_km`.
3. Tras el commit: guardar la posición en Redis (`fleetsync:fleet:position:<vehicleId>`) y publicar `VehiclePositionUpdatedEvent` → `/topic/fleet.positions`.
Las lecturas atrasadas (más antiguas que la última) se guardan en el histórico pero no mueven el marcador.

### HU-04-03 Mapa de flota en vivo
Como operador quiero ver todas las unidades en un mapa que se actualiza solo.
- Al abrir: `GET /api/v1/tracking/positions` (snapshot desde Redis; si falta, desde `vehicle`). Luego suscripción a `/topic/fleet.positions` y `/topic/fleet.status`.
- Marcador por vehículo, color según estado, rotado según rumbo. Popup: placa, marca/modelo, estado, velocidad, última actualización, cliente y contrato si está alquilado, enlace al detalle.
- Lista lateral sincronizada (clic en la lista centra el mapa y viceversa). Filtros: estado, categoría, búsqueda por placa.
- Vehículo sin reporte hace más de 10 min → marcador atenuado e indicador "Sin señal desde HH:mm".
- Indicador de conexión del canal (Conectado / Reconectando).

### HU-04-04 Recorrido histórico
- En el detalle del vehículo, elegir rango (máx. 7 días) y ver la polilínea del recorrido con puntos de inicio/fin; datos de `vehicle_telemetry` muestreados a máximo 2 000 puntos.

### HU-04-05 Simulador GPS (perfil dev)
- Si `TRACKING_SIMULATOR_ENABLED=true` y perfil `dev`, un job cada `TRACKING_SIMULATOR_INTERVAL_MS` genera una lectura para cada vehículo `ALQUILADO` con `gps_device_id` (o les asigna uno simulado `SIM-<placa>` al arrancar).
- Movimiento aleatorio continuo dentro de Lima Metropolitana (lat −12.25 a −11.85, lng −77.15 a −76.85), velocidad 0–80 km/h, odómetro creciente, combustible decreciente.
- Invoca el mismo `TelemetryService.ingest(...)` que el endpoint (no llama por HTTP), así prueba todo el flujo.
- Los vehículos `DISPONIBLE` permanecen fijos en su última posición (cochera).

### HU-04-06 Purga de telemetría
- Job diario 03:00 elimina `vehicle_telemetry` con `recorded_at` anterior a `TELEMETRY_RETENTION_DAYS` días, en lotes de 5 000.

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-04-01 | Latitud ∈ [−90, 90], longitud ∈ [−180, 180], velocidad ≥ 0, rumbo 0–359, combustible 0–100. Fuera de rango → 400. |
| RN-04-02 | `recordedAt` no puede estar más de 2 min en el futuro ni ser anterior a 24 h → 422 `INVALID_RECORDED_AT`. |
| RN-04-03 | La comparación de la API key usa comparación en tiempo constante; la key nunca se registra en logs. |
| RN-04-04 | El evento de posición se publica como máximo 1 vez por segundo por vehículo (se descartan intermedios para el WebSocket, no para la BD). |
| RN-04-05 | Un cambio de estado de vehículo (PRD-03/05/06) publica `VehicleStatusChangedEvent` → `/topic/fleet.status`. |
| RN-04-06 | El cliente WebSocket nunca envía datos de negocio; el canal es solo servidor → cliente. |

## 7. Modelo de datos
`vehicle_telemetry(id UUID, vehicle_id, latitude, longitude, speed_kmh, heading_deg, odometer_km, fuel_level_pct, engine_on, recorded_at, received_at)` — índice `idx_vehicle_telemetry_vehicle_time (vehicle_id, recorded_at)`. Solo inserciones; sin `@Version`.

Redis — última posición (hash, TTL 24 h):
```
fleetsync:fleet:position:<vehicleId>
  lat, lng, speedKmh, headingDeg, recordedAt, status, plate
```

## 8. API REST
| Método y ruta | Auth / permiso | Descripción |
|---|---|---|
| `POST /api/v1/tracking/telemetry` | `X-Device-Key` | HU-04-01 |
| `POST /api/v1/tracking/telemetry/batch` | `X-Device-Key` | Lote ≤ 100 |
| `GET /api/v1/tracking/positions` | `tracking.read` | Snapshot de todos los vehículos activos. Filtros `status`, `categoryId` |
| `GET /api/v1/tracking/vehicles/{vehicleId}/route?from=&to=` | `tracking.read` | HU-04-04 |

## 9. Tiempo real

### 9.1 Flujo
```
GPS / simulador ──HTTP──▶ TelemetryController ──▶ TelemetryService (@Transactional)
                                                      │ insert telemetry, update vehicle
                                                      ▼ AFTER_COMMIT
                                               RealtimePublisher
                                                      │ PUBLISH fleetsync:events:realtime
                                                      ▼
                                   Redis Pub/Sub ──▶ RealtimeRedisListener (cada instancia)
                                                      │ SimpMessagingTemplate.convertAndSend
                                                      ▼
                                    /topic/fleet.positions ──WS──▶ Angular RealtimeService ──▶ mapa
```
Con una sola instancia el flujo es igual (la instancia se escucha a sí misma); así no hay que cambiar código al escalar.

### 9.2 Mensajes
`/topic/fleet.positions`
```json
{ "type": "VEHICLE_POSITION", "vehicleId": "…", "plate": "ABC-123", "latitude": -12.046374,
  "longitude": -77.042793, "speedKmh": 42.5, "headingDeg": 180, "status": "ALQUILADO",
  "recordedAt": "2026-10-08T15:04:05Z", "occurredAt": "2026-10-08T15:04:06Z" }
```
`/topic/fleet.status`
```json
{ "type": "VEHICLE_STATUS_CHANGED", "vehicleId": "…", "plate": "HLX-900",
  "previousStatus": "DISPONIBLE", "newStatus": "MANTENIMIENTO", "reason": "Mantenimiento 5 000 km",
  "occurredAt": "2026-10-08T15:10:00Z" }
```
Envelope en Redis Pub/Sub: `{ "destination": "/topic/fleet.positions", "userId": null, "payload": { ... } }` (`userId` se usa para `/user/queue/**`, PRD-09).

### 9.3 Seguridad del canal
Según `CLAUDE.md` §8.2: JWT en el frame `CONNECT`, permiso `tracking.read` validado en cada `SUBSCRIBE` a `/topic/fleet.*`. Heartbeat 10 s/10 s. Al expirar el access token, el frontend se reconecta con el nuevo token.

## 10. Frontend
| Componente | Responsabilidad |
|---|---|
| `RealtimeService` (core/realtime) | Conexión `@stomp/rx-stomp`, token en `connectHeaders`, reconexión con backoff, `watch(destination)` como Observable |
| `TrackingService` | Snapshot REST + merge con eventos WS en un `signal`/`BehaviorSubject<Map<vehicleId, Position>>` |
| `FleetMapComponent` | Leaflet + OSM, marcadores reutilizados (mover, no recrear), clustering si > 100 vehículos |
| `VehicleStatusListComponent` | Lista sincronizada con el mapa |
| `VehicleRouteComponent` | Polilínea del recorrido histórico |

Ruta: `/monitoreo` (requiere `tracking.read`). Centro inicial: Lima (−12.0464, −77.0428), zoom 12.

## 11. Requisitos no funcionales
- La ingesta no debe bloquearse si Redis falla: se guarda en BD y se registra un warning (no hay difusión hasta que Redis vuelva; el mapa se recupera con el snapshot).
- Lecturas de `vehicle_telemetry` siempre por `(vehicle_id, recorded_at)` para usar el índice.
- Dependencia nueva: `spring-boot-starter-websocket`.

## 12. Casos de prueba mínimos
1. Ingesta con API key inválida → 401; con dispositivo desconocido → 404.
2. Lectura válida actualiza `vehicle.current_*` y publica un evento después del commit.
3. Lectura más antigua que la última → se guarda, no actualiza `vehicle` ni publica.
4. `recordedAt` 10 min en el futuro → 422.
5. SUBSCRIBE a `/topic/fleet.positions` con usuario FINANZAS → frame `ERROR` / rechazo.
6. CONNECT sin token → rechazado.
7. Throttling: 5 lecturas del mismo vehículo en 1 s → 5 filas en BD, 1 evento WS.
8. Purga elimina solo registros anteriores a la retención.

## 13. Implementación (etapa 7, 2026-10-08)
- Backend: `TrackingController`, `DeviceApiKeyFilter` (X-Device-Key en tiempo constante), `TelemetryService` (ingesta), `TrackingService` (snapshot y recorrido), `PositionCacheService` (posición en Redis + throttling), `GpsSimulatorJob` (dev) y `TelemetryPurgeJob`; los dos jobs implementan `ManualJob`.
- Frontend: `/monitoreo` (Leaflet + OSM, `FleetTracker` con snapshot + WebSocket, lista sincronizada, leyenda, "Ver toda la flota"), panel "Recorrido" en el detalle del vehículo (24 h / 3 días / 7 días) y `fs-live-indicator` compartido.
- Ajustes respecto a lo escrito arriba:
  - La última posición se actualiza con un `UPDATE` JPQL que **no incrementa `version`** (si no, cada lectura cada 5 s haría fallar con 409 las ediciones del personal) y que descarta en la misma sentencia las lecturas atrasadas.
  - `recordedAt` se normaliza a microsegundos al ingresar (PostgreSQL redondea; sin esto la posición de Redis parecía más antigua que la de la BD).
  - El rate limit por dispositivo se aplica en `TelemetryService` (el dispositivo viene en el body); las rutas de ingesta quedan fuera del límite general por IP. Un lote cuenta como una petición por cada dispositivo distinto. Un lote es todo o nada.
  - Throttling (RN-04-04) con una clave Redis `fleetsync:fleet:throttle:<vehicleId>` de 1 s, válida con varias instancias; si Redis falla no se difunde (la BD sí se actualiza).
  - "Sin señal" solo aplica a vehículos `ALQUILADO`: los de cochera no reportan y marcarlos sería ruido.
  - El snapshot incluye vehículos sin posición (la lista los muestra como "Sin ubicación registrada") y el contrato en curso (`ACTIVO`/`VENCIDO`) para el popup.
  - El recorrido se muestrea en la BD (`row_number()`), no en memoria; rango inválido o > 7 días → 422 `INVALID_ROUTE_RANGE`.
  - El mensaje de `/topic/fleet.status` usa `type = VEHICLE_STATUS_CHANGED` e incluye `reason`, como en §9.2.
  - Variable nueva: `TELEMETRY_PURGE_CRON` (por defecto `0 0 3 * * *`).
- Pruebas: `TrackingIT` (casos 1–4 y 8, snapshot, lote, recorrido, regresión de microsegundos) y `RealtimeIT` (casos 5 y 7).

## 14. Decisiones abiertas
- ¿Mostrar al CLIENTE la ubicación de su vehículo alquilado? Fuera de alcance por privacidad del operador; podría agregarse con un permiso `tracking.read_own`.
