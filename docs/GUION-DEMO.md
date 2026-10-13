# Guion de demostración — FleetSync

Duración aproximada: 15 minutos. Requisitos: la aplicación en marcha con los datos demo (perfil `dev`, ver `README.md`) y, si se quiere ver el mapa en movimiento, `TRACKING_SIMULATOR_ENABLED=true`. Contraseña de todos los usuarios: `SEED_DEFAULT_PASSWORD`.

Conviene abrir **dos ventanas** (una normal y una privada) para mostrar el tiempo real entre sesiones.

## 1. Gerencia: el dashboard en vivo (2 min) — `admin@fleetsync.com`
1. **Inicio**: seis indicadores (flota, ocupación 60 %, ingresos del mes, contratos por vencer, mantenimientos, morosos), ingresos de 6 meses, solicitudes por revisar y alertas recientes. Indicador "En vivo".
2. Clic en **Clientes morosos** → lista filtrada (Jorge Salas, factura vencida hace más de 90 días).
3. **Reportes** → Ocupación (atajo "Últimos 3 meses" agrupa por semana), Ingresos (cobrado vs. facturado, por método y categoría), Clientes morosos (tramos de antigüedad) y **Exportar CSV**.

## 2. Cliente: del catálogo a la solicitud (3 min) — `carlos@mail.com` (ventana privada)
1. **Inicio del portal**: alquiler activo y saldo pendiente.
2. **Alquilar vehículo**: catálogo solo con vehículos disponibles; abrir uno, ver fotos y tarifa.
3. **Solicitar alquiler** con fechas → cotización con IGV → "Enviar solicitud".
4. **Mis autos**: la solicitud aparece "En revisión"; el modal muestra los SLA garantizados del contrato activo.

## 3. Operación: aprobar, entregar y monitorear (5 min) — `operador@fleetsync.com`
1. La campana muestra la notificación **Solicitud nueva** (llegó en vivo).
2. **Alquileres → Solicitudes pendientes**: aprobar con condiciones (garantía, kilometraje). En la ventana del cliente aparece la notificación "Solicitud aprobada".
3. Desde el día de inicio, **Entregar vehículo**: acta con km y combustible → contrato ACTIVO, vehículo ALQUILADO y primera factura emitida.
4. **Monitoreo**: mapa con los vehículos; el estado cambia sin recargar. Seleccionar uno y ver su recorrido.
5. **Mantenimiento**: calendario; iniciar el mantenimiento de QRS-321 → en el mapa pasa a "Mantenimiento" al instante; completarlo lo libera.
6. **Contrato CTR-2026-001042**: panel de SLA (disponibilidad ≥ 95 %, tiempo de reemplazo ≤ 24 h) y registrar una medición manual que incumple → alerta inmediata.

## 4. Finanzas: cobranza (3 min) — `finanzas@fleetsync.com`
1. Dejar el **dashboard** abierto en una ventana.
2. **Facturación** → B001-00000889 (saldo S/ 450) → **Registrar pago** (Yape con número de operación) → recibo REC-.
3. Volver al dashboard: **Ingresos del mes** se actualiza solo en unos segundos.
4. **Pagos**: anular un pago con motivo; la factura recalcula su saldo y estado.

## 5. Administración y seguridad (2 min) — `admin@fleetsync.com`
1. **Roles y permisos**: quitar un permiso al rol OPERADOR → el menú del operador lo refleja al recargar.
2. **Auditoría**: los cambios anteriores con usuario, fecha y valores antes/después.
3. Mencionar: JWT con refresh rotativo, bloqueo tras 5 intentos fallidos, rate limit con Redis, 404 en recursos de otro cliente, jobs programados con lock (vencimientos, facturas periódicas, SLA, snapshots de KPIs).

## Después de la demo
Las acciones crean datos (solicitudes, pagos, mediciones). Para volver al estado inicial: `cd infra && docker compose down -v && docker compose up -d` y reiniciar el backend (el seed se vuelve a cargar).
