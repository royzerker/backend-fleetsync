# PRD-01 — Autenticación, usuarios, roles, permisos y auditoría

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Must |
| Depende de | — |
| Tablas | `role`, `permission`*, `role_permission`*, `user_account`, `refresh_token`, `password_reset_token`, `audit_log` |
| Mockups | Fig. 7 Login, Fig. 8 Crear cuenta |

## 1. Resumen y problema
Hoy la empresa no controla quién ve o modifica la información: contratos en Excel, pagos en papel y coordinación por WhatsApp. FleetSync necesita autenticación sin estado (JWT), cuatro roles con permisos granulares, protección contra fuerza bruta y una bitácora de operaciones sensibles.

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Todo endpoint protegido por permiso | 100 % de endpoints con `@PreAuthorize` o en la lista pública cerrada (verificado por prueba) |
| Login rápido | p95 de `POST /auth/login` < 500 ms |
| Resistencia a fuerza bruta | Cuenta bloqueada tras 5 intentos fallidos; IP limitada a 10 req/min en `/auth/**` |
| Trazabilidad | 100 % de operaciones sensibles (ver RN-01-12) registradas en `audit_log` |

## 3. Alcance
**Incluye**: registro de clientes, login, refresh con rotación, logout, `/auth/me`, cambio de contraseña propio, gestión de usuarios internos, gestión de permisos por rol, restablecimiento de contraseña asistido por administrador, rate limiting, bloqueo por intentos, auditoría.
**Fuera de alcance**: login social/OAuth, 2FA, envío de correos (D-10), creación de roles nuevos desde la UI (los 4 roles son fijos; sus permisos sí son editables).

## 4. Actores y permisos
| Actor | Permisos del módulo |
|---|---|
| Visitante | `register`, `login`, `refresh` (públicos) |
| Cualquier autenticado | `/auth/me`, `/auth/logout`, cambiar su contraseña |
| ADMINISTRADOR | `user.read`, `user.create`, `user.update`, `user.deactivate`, `role.read`, `role.update`, `audit.read` |

## 5. Historias de usuario

### HU-01-01 Registro de cliente
Como visitante quiero crear mi cuenta para solicitar alquileres.
- **Dado** nombre completo, tipo de documento (`DNI`, `CE`, `PASAPORTE`, `RUC`), número, correo, teléfono, contraseña y confirmación válidos, **cuando** envío el formulario, **entonces** se crean en una transacción `user_account` (rol `CLIENTE`) y `client` (`client_type` = `EMPRESA` si es RUC, si no `PERSONA`), y recibo tokens como en el login.
- **Dado** un correo ya usado en `user_account` o `client`, **entonces** 409 `EMAIL_ALREADY_EXISTS`.
- **Dado** un documento ya registrado **sin** cuenta (cliente creado por el personal) y el mismo correo, **entonces** se vincula la nueva cuenta a ese `client` existente en vez de crear otro.
- **Dado** un documento ya registrado con otra cuenta o con otro correo, **entonces** 409 `DOCUMENT_ALREADY_EXISTS`.

### HU-01-02 Iniciar sesión
- **Dado** correo y contraseña correctos de un usuario activo, **entonces** recibo `accessToken`, `refreshToken`, `expiresIn` y el perfil (`id`, `fullName`, `email`, `role`, `permissions`), y se actualiza `last_login_at`.
- **Dado** credenciales incorrectas o usuario inactivo, **entonces** 401 con el mensaje genérico "Credenciales inválidas".
- **Dado** 5 intentos fallidos seguidos para el mismo correo, **entonces** la cuenta queda bloqueada 15 min (423 `ACCOUNT_TEMPORARILY_LOCKED` + `Retry-After`) aunque la contraseña sea correcta. El contador también aplica a correos inexistentes, por lo que el 423 no revela si la cuenta existe.

### HU-01-03 Renovar sesión
- **Dado** un refresh token vigente y no revocado, **entonces** recibo un nuevo par de tokens y el refresh anterior queda revocado.
- **Dado** un refresh token ya revocado (reutilización), **entonces** 401 y se revocan **todos** los refresh tokens del usuario.

### HU-01-04 Cerrar sesión
- **Cuando** hago logout, **entonces** mi refresh token se revoca y el `jti` del access token entra en la denylist de Redis hasta su expiración; usar ese access token devuelve 401.

### HU-01-05 Ver mi sesión
- `GET /auth/me` devuelve el usuario autenticado con su rol, permisos y, si es CLIENTE, el `clientId` y si su perfil está completo (`profileComplete`).

### HU-01-06 Cambiar mi contraseña
- Requiere contraseña actual (si no coincide: 422 `INVALID_CURRENT_PASSWORD`; si la nueva es igual: 422 `PASSWORD_UNCHANGED`).
- Al cambiarla se revocan **todos** los refresh tokens, el access token actual entra en la denylist y la respuesta trae una sesión nueva (`AuthResponse`) para que el frontend continúe sin pedir login. *(Ajuste de implementación: el backend no puede identificar con certeza "el refresh token de la sesión actual", así que se cierra todo y se emite una sesión nueva.)*

### HU-01-07 Gestionar usuarios internos (ADMINISTRADOR)
- Listar con filtros (rol, activo, búsqueda por nombre/correo), crear (rol ADMINISTRADOR, OPERADOR o FINANZAS; contraseña inicial), editar nombre/teléfono/rol, activar/desactivar.
- Desactivar un usuario revoca sus refresh tokens.
- Un administrador no puede desactivarse a sí mismo ni quitarse el rol ADMINISTRADOR si es el último administrador activo (422 `LAST_ADMIN`).
- Los usuarios CLIENTE se gestionan desde PRD-02; este listado los excluye por defecto.

### HU-01-08 Restablecer contraseña asistido
Como administrador quiero generar un enlace de restablecimiento para un usuario que olvidó su contraseña, y enviárselo por el canal que la empresa ya usa.
- `POST /users/{id}/password-reset` crea un `password_reset_token` (válido 30 min, se guarda el hash) y devuelve **una sola vez** la URL `.../reset-password?token=...`.
- `POST /auth/reset-password` (público) con token y nueva contraseña: valida hash, vigencia y que no esté usado; marca `used_at`, cambia la contraseña y revoca todos los refresh tokens. Token inválido, usado o vencido: 422 `INVALID_RESET_TOKEN`. Generar un enlace nuevo invalida los anteriores sin usar.
- El enlace "Olvidé mi contraseña" del login muestra: "Contacta al administrador para restablecer tu contraseña".

### HU-01-09 Gestionar permisos por rol (ADMINISTRADOR)
- Ver los 4 roles con sus permisos agrupados por módulo y marcar/desmarcar permisos.
- No se pueden quitar permisos al rol ADMINISTRADOR (422 `ADMIN_ROLE_IMMUTABLE`).
- Al guardar se invalida la caché de permisos del rol en Redis; el cambio aplica en la siguiente petición de los usuarios afectados.

### HU-01-10 Consultar auditoría (ADMINISTRADOR)
- Listado paginado de `audit_log` filtrable por usuario, entidad, acción y rango de fechas; detalle con `old_values` / `new_values`.

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-01-01 | El correo es el usuario de login; se normaliza a minúsculas y sin espacios. Único en `user_account`. |
| RN-01-02 | Contraseña: mínimo 8 caracteres, al menos una letra y un número. Hash BCrypt (costo 10–12). |
| RN-01-03 | Access token JWT HS256, 15 min (`JWT_ACCESS_EXPIRATION_MS`). Claims: `sub` (UUID usuario), `jti`, `role`, `iat`, `exp`. Sin permisos ni datos personales. |
| RN-01-04 | Refresh token: 32 bytes aleatorios en Base64URL, 7 días. Solo se guarda `SHA-256` en `refresh_token.token_hash`. Rotación obligatoria. |
| RN-01-05 | Las autoridades de Spring Security = códigos de permiso del rol del usuario + `ROLE_<code>`. |
| RN-01-06 | En cada petición se verifica: firma, expiración, `jti` no en denylist, usuario existe y `is_active = true`. |
| RN-01-07 | Rate limit por IP en `/auth/**` (`AUTH_RATE_LIMIT_PER_MINUTE`) y general por usuario (`API_RATE_LIMIT_PER_MINUTE`). |
| RN-01-08 | Bloqueo por cuenta tras `LOGIN_MAX_FAILED_ATTEMPTS` fallos durante `LOGIN_LOCK_MINUTES`; un login exitoso reinicia el contador. |
| RN-01-09 | El registro público solo crea usuarios con rol CLIENTE. Ignorar cualquier campo `role` enviado. |
| RN-01-10 | Un job diario elimina `refresh_token` expirados o revocados hace más de 30 días y `password_reset_token` usados o expirados. |
| RN-01-11 | Debe existir siempre al menos un ADMINISTRADOR activo. |
| RN-01-12 | Se auditan: LOGIN, LOGOUT, cambios de usuario/rol/permisos, y CREATE/UPDATE/STATUS_CHANGE de `contract`, `invoice`, `payment`, `vehicle` (estado y tarifa), `client` (estado). Nunca se guardan contraseñas, hashes ni tokens en `old_values`/`new_values`. |
| RN-01-13 | La auditoría se escribe en la misma transacción que la operación auditada (si la operación falla, no queda registro). LOGIN fallido no se audita en BD (solo log). |

## 7. Modelo de datos

### Tablas nuevas (aprobadas, D-03)
```
permission
  id            UUID PK
  code          VARCHAR(60)  NOT NULL UNIQUE   -- 'vehicle.read'
  name          VARCHAR(100) NOT NULL          -- 'Ver vehículos'
  module        VARCHAR(30)  NOT NULL          -- 'FLOTA'
  description   VARCHAR(255) NULL
  created_at    timestamptz  NOT NULL

role_permission
  role_id        UUID FK → role(id)        ON DELETE CASCADE
  permission_id  UUID FK → permission(id)  ON DELETE CASCADE
  PK (role_id, permission_id)
```
Mapeo JPA: `@ManyToMany(fetch = LAZY)` en `Role` con `@JoinTable(name = "role_permission")` (relación unidireccional justificada: no hay atributos extra en la tabla intermedia). La carga de permisos para autenticación usa una consulta dedicada (`JOIN FETCH`) y caché en Redis.

### Tablas existentes
- `role(code, name, description)` — códigos fijos: `ADMINISTRADOR`, `OPERADOR`, `FINANZAS`, `CLIENTE`.
- `user_account(role_id, email, password_hash, full_name, phone, is_active, last_login_at)`.
- `refresh_token(user_account_id, token_hash, expires_at, revoked_at)`.
- `password_reset_token(user_account_id, token_hash, expires_at, used_at)`.
- `audit_log(user_account_id, action, entity_name, entity_id UUID, old_values jsonb, new_values jsonb, ip_address)`. Nota: `entity_id` pasa a `UUID`.

Enums: `AuditAction { CREATE, UPDATE, DELETE, STATUS_CHANGE, LOGIN, LOGOUT }`.

## 8. API REST

| Método y ruta | Permiso | Descripción |
|---|---|---|
| `POST /api/v1/auth/register` | público | HU-01-01 |
| `POST /api/v1/auth/login` | público | HU-01-02 |
| `POST /api/v1/auth/refresh` | público | HU-01-03 |
| `POST /api/v1/auth/logout` | autenticado | HU-01-04. Body: `refreshToken` |
| `GET /api/v1/auth/me` | autenticado | HU-01-05 |
| `PUT /api/v1/auth/me/password` | autenticado | HU-01-06 |
| `POST /api/v1/auth/reset-password` | público | HU-01-08 (con token) |
| `GET /api/v1/users` | `user.read` | Paginado; filtros `role`, `active`, `q` |
| `GET /api/v1/users/{id}` | `user.read` | |
| `POST /api/v1/users` | `user.create` | |
| `PUT /api/v1/users/{id}` | `user.update` | Nombre, teléfono, rol |
| `PATCH /api/v1/users/{id}/active` | `user.deactivate` | Body `{ "active": false }` |
| `POST /api/v1/users/{id}/password-reset` | `user.update` | Devuelve URL de un solo uso |
| `GET /api/v1/roles` | `role.read` | Roles con permisos |
| `GET /api/v1/permissions` | `role.read` | Catálogo agrupado por módulo |
| `PUT /api/v1/roles/{id}/permissions` | `role.update` | Body `{ "permissionCodes": [...] }` (reemplazo total) |
| `GET /api/v1/audit-logs` | `audit.read` | Filtros `userId`, `entityName`, `entityId`, `action`, `from`, `to` |

Ejemplo `POST /auth/login` → 200:
```json
{
  "accessToken": "eyJ...",
  "refreshToken": "q8Vt...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": "8f1c...", "fullName": "Luis Operador", "email": "operador@fleetsync.com",
    "role": "OPERADOR", "permissions": ["vehicle.read", "contract.approve", "..."],
    "clientId": null, "profileComplete": null
  }
}
```

## 9. Componentes técnicos
Implementado en la etapa 2 (2026-10-08):
- `security/SecurityConfig` (cadena de filtros, CORS, stateless, `PUBLIC_ENDPOINTS` y `PUBLIC_AUTH_ENDPOINTS`), `JwtService`, `JwtAuthenticationFilter`, `ProblemDetailSecurityHandler` (entry point + access denied, delegan en `GlobalExceptionHandler`).
- `RateLimitFilter` + `RateLimitService` (ventana fija de 1 min, script Lua), `LoginAttemptService`, `TokenDenylistService`, `PermissionCacheService` (`@Cacheable`, invalidación después del commit).
- `UserPrincipal` (record, autoridades = permisos + `ROLE_<code>`), `CustomUserDetailsService`, `CurrentUserProvider`, `SecureTokens` (tokens opacos y SHA-256).
- `service/AuditService.record(...)` / `recordAs(...)` con `Propagation.MANDATORY` (RN-01-13) y `AuditService.values(...)` para armar los mapas.
- Validaciones reutilizables en `dto/validation`: `@ValidPassword`, `@PeruvianPhone`, `@ValidDocument` (+ `DocumentRules`).
- `scheduler/TokenCleanupJob` (03:30, `TOKEN_CLEANUP_CRON`).

Códigos de error del módulo: `INVALID_CREDENTIALS` (401), `ACCOUNT_TEMPORARILY_LOCKED` (423), `RATE_LIMIT_EXCEEDED` (429), `INVALID_REFRESH_TOKEN` (401), `TOKEN_VALIDATION_UNAVAILABLE` (503), `EMAIL_ALREADY_EXISTS` / `DOCUMENT_ALREADY_EXISTS` (409), `INVALID_CURRENT_PASSWORD`, `PASSWORD_UNCHANGED`, `INVALID_RESET_TOKEN`, `INVALID_ROLE`, `LAST_ADMIN`, `CANNOT_DEACTIVATE_SELF`, `USER_INACTIVE`, `ADMIN_ROLE_IMMUTABLE`, `UNKNOWN_PERMISSION` (422).

## 10. Frontend
| Pantalla | Ruta | Notas |
|---|---|---|
| Login (Fig. 7) | `/login` | Redirige por rol: CLIENTE → `/portal`, resto → `/dashboard` |
| Crear cuenta (Fig. 8) | `/registro` | Agregar tipo y número de documento al mockup |
| Restablecer contraseña | `/reset-password?token=` | |
| Usuarios | `/admin/usuarios` | Tabla + diálogo crear/editar + acción "Generar enlace de restablecimiento" (muestra URL con botón copiar) |
| Roles y permisos | `/admin/roles` | Matriz de checkboxes por módulo |
| Auditoría | `/admin/auditoria` | Tabla filtrable + panel de detalle con diff JSON |

`authGuard`, `permissionGuard(['user.read'])`, directiva `*hasPermission`.

## 11. Requisitos no funcionales
- Ninguna respuesta ni log incluye contraseñas, hashes o tokens completos.
- Mensajes de error de autenticación genéricos.
- La lista de endpoints públicos está en un solo lugar (`SecurityConfig`).

## 12. Casos de prueba mínimos
1. Endpoint protegido sin token → 401; con token sin permiso → 403; con permiso → 200.
2. Login con contraseña incorrecta 5 veces → sexto intento con contraseña correcta rechazado.
3. Refresh rota el token; reutilizar el anterior revoca todos.
4. Logout → el access token deja de funcionar.
5. Registro con documento existente sin cuenta y mismo correo → vincula al cliente existente.
6. Registro enviando `role: ADMINISTRADOR` → se crea como CLIENTE.
7. Quitar `vehicle.read` a OPERADOR → la siguiente petición del operador a `GET /vehicles` devuelve 403.
8. Desactivar al último administrador → 422.
9. Prueba de arquitectura: todo método de controller tiene `@PreAuthorize` o su ruta está en la lista pública.

### Agregado en la etapa 12 (2026-10-09)
- **Primer administrador** (instalación sin datos demo): al arrancar, si no hay ningún ADMINISTRADOR activo y están `ADMIN_BOOTSTRAP_EMAIL` y `ADMIN_BOOTSTRAP_PASSWORD` (12+ caracteres), se crea uno (`config/seed/AdminBootstrapSeeder`). Si el correo ya existe o la contraseña es corta, no se crea y se registra el motivo (nunca la contraseña). Prueba: `AdminBootstrapSeederTest`.

## 13. Decisiones abiertas
- **Correo para "Olvidé mi contraseña"**: con D-10 no hay envío de correos; se usa el flujo asistido HU-01-08. Si más adelante se habilita SMTP, el mismo `password_reset_token` sirve para el flujo por correo.
