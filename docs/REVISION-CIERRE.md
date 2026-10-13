# Revisión de cierre (etapa 12) — 2026-10-09

## 1. Seguridad
Revisión manual guiada por `CLAUDE.md` §6 y la lista del plan.

| Tema | Resultado |
|---|---|
| Endpoints públicos | Lista cerrada en `SecurityConfig` (`PUBLIC_ENDPOINTS`, `PUBLIC_AUTH_ENDPOINTS` solo POST, `DEVICE_ENDPOINTS` con `X-Device-Key` en tiempo constante). `SecurityArchitectureIT` falla si una ruta nueva no tiene `@PreAuthorize`. ✅ |
| Autorización por recurso | Todos los endpoints a los que llega el CLIENTE (`contract.read`, `invoice.read`, `payment.read`, `contracts/{id}/slas`, `/me/*`) filtran con `ClientScope` o devuelven 404 si el recurso es ajeno (listados, detalle, actas, PDF, facturas del contrato, totales, SLA). ✅ |
| Secretos y logs | Sin contraseñas, tokens ni claves en logs; el login fallido no registra el correo. JWT HS256 con secreto ≥ 256 bits validado al arrancar; refresh tokens opacos con hash SHA-256; enlace de restablecimiento generado por el administrador. ✅ |
| Archivos | Imágenes validadas por contenido y tamaño; nombres UUID; `/uploads` solo lectura con `X-Content-Type-Options: nosniff`. ✅ |
| CORS y WebSocket | Orígenes desde `CORS_ALLOWED_ORIGINS` (nunca `*`); el handshake `/ws` usa los mismos orígenes; autenticación en STOMP `CONNECT` y permiso por destino en `SUBSCRIBE`. ✅ |
| Rate limit y fuerza bruta | Redis por usuario/IP, por dispositivo y en `/auth/**`; bloqueo tras 5 fallos. ✅ |
| CSV | Prefijo `'` en textos que empiezan con `= + - @` (inyección de fórmulas). ✅ |

**Correcciones aplicadas**
1. **Primer administrador en producción**: sin datos demo no había forma de iniciar sesión. `AdminBootstrapSeeder` lo crea si no existe ningún ADMINISTRADOR activo y están `ADMIN_BOOTSTRAP_EMAIL` / `ADMIN_BOOTSTRAP_PASSWORD` (12+ caracteres).
2. **Perfil `prod`** (`application-prod.properties`): `ddl-auto=validate`, Swagger, detalles de salud, jobs manuales, simulador y datos demo deshabilitados; `forward-headers-strategy=native` detrás de nginx (IP real para el rate limit); errores sin mensaje ni traza.
3. **Cabeceras del frontend** (nginx): CSP (`script-src 'self'`), `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, `server_tokens off`.
4. **CSP vs. CSS crítico**: el build de Angular insertaba un script inline (Beasties) para activar la hoja de estilos; con la CSP la app quedaba sin estilos. Se desactivó `inlineCritical` en la configuración de producción.

**Riesgos aceptados / recomendaciones**
- `spring.profiles.default=dev`: en producción hay que fijar `SPRING_PROFILES_ACTIVE=prod` (la imagen Docker ya lo hace).
- El registro responde 409 si el correo existe (revela que hay cuenta); aceptado por usabilidad (PRD-01).
- `API_RATE_LIMIT_PER_MINUTE=60` es estricto para un usuario que navega rápido (se vio un 429 recorriendo 14 vistas en un minuto); para producción se sugiere 120.
- HTTPS y HSTS quedan a cargo del proxy o balanceador del despliegue.

## 2. Calidad
Revisión dirigida (no exhaustiva por módulo) de lo que salió en las etapas y en las pruebas de cierre:
- Las líneas de factura se ordenaban por UUID aleatorio (el descuento SLA podía salir antes del alquiler): ahora `@OrderBy("lineTotal DESC")`.
- Eliminado código muerto: vista `ComingSoon` y su helper de rutas (todos los módulos están implementados).
- Sin `TODO`, `System.out` ni `console.log` en el código de producción.
- Pendientes funcionales documentados en `docs/prd/README.md` §8 (RN-05-05, recálculo de snapshots por rango, SLA por defecto).

## 3. Pruebas
| Suite | Resultado |
|---|---|
| Backend `./mvnw test` (unitarias + integración con Testcontainers) | 204 pruebas (201 de la suite + 3 de `AdminBootstrapSeederTest`), 0 fallos |
| Frontend `npm test` (Vitest) | 54 pruebas |
| E2E `npm run e2e` (Playwright) | 3 recorridos (CLIENTE, OPERADOR, FINANZAS) en verde contra `ng serve` + backend dev **y** contra Docker (`prod` + nginx) |
| Revisión visual | 19 vistas en tablet (768 px) sin scroll horizontal; detector `impeccable` sin hallazgos reales (solo el falso positivo de `[src]` de Angular) |
