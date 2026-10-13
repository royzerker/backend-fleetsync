# backend-fleetsync

API de **FleetSync**, el sistema de alquiler de flotas vehiculares para una empresa peruana: catálogo y solicitudes de los clientes, contratos con actas de entrega y devolución, monitoreo GPS en tiempo real, mantenimiento, SLA, facturación y pagos, alertas y un dashboard de KPIs en vivo con reportes.

Proyecto del curso Desarrollo Web Integrado (UTP, ciclo 8). El frontend vive en el repositorio **`front-fleetsync`**.

**Stack:** Java 21 · Spring Boot 4 · PostgreSQL 16 · Redis 7 · WebSocket (STOMP) · JWT · Docker Compose.

---

## Cómo ejecutarlo, paso a paso

### 1. Requisitos (una sola vez)

- **Java 21** y **Docker** abierto.

### 2. Clonar

```bash
git clone <url>/backend-fleetsync.git
cd backend-fleetsync
```

### 3. Crear el `.env`

```bash
cp .env.example .env
```

Edita el `.env` y completa los valores marcados con `CAMBIAR`:

| Variable | Valor |
|---|---|
| `JWT_SECRET` | El resultado de `openssl rand -base64 48` |
| `TRACKING_DEVICE_API_KEY` | Cualquier texto largo (clave de los dispositivos GPS) |
| `SEED_DEFAULT_PASSWORD` | La contraseña que tendrán los usuarios de demostración |

### 4. Arrancar la aplicación

Desde la terminal:

```bash
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
```

O desde IntelliJ: abre `FleetsyncBackendApplication` y presiona ▶.

Al arrancar, Spring Boot **levanta solo PostgreSQL y Redis** desde `compose.yaml` (no hace falta ejecutar `docker compose`), Hibernate crea las tablas y el perfil `dev` carga datos de demostración. Sabrás que está listo cuando veas:

```
Started FleetsyncBackendApplication in X seconds
```

Al detener la aplicación, Spring Boot detiene los contenedores; los datos se conservan en los volúmenes de Docker.

### 5. Probarlo

- Swagger UI: `http://localhost:8080/swagger-ui.html` (solo perfil `dev`)
- Health: `http://localhost:8080/actuator/health`

```bash
curl -s localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@fleetsync.com","password":"<SEED_DEFAULT_PASSWORD>"}'
```

Usuarios de demostración (contraseña: `SEED_DEFAULT_PASSWORD`):

| Usuario | Rol | Para mostrar |
|---|---|---|
| `admin@fleetsync.com` | ADMINISTRADOR | Todo, usuarios, roles y permisos, auditoría |
| `operador@fleetsync.com` | OPERADOR | Monitoreo, flota, mantenimiento, contratos, aprobaciones, SLA |
| `finanzas@fleetsync.com` | FINANZAS | Facturación, pagos, morosidad, reportes y exportación |
| `carlos@mail.com` | CLIENTE | Portal: catálogo, solicitudes, mis autos, mis facturas |

Guion de demostración paso a paso: [`docs/GUION-DEMO.md`](docs/GUION-DEMO.md).

---

## Pruebas

```bash
./mvnw test        # unitarias (*Test) + integración (*IT) con Testcontainers (requiere Docker)
```

Las pruebas no usan el `.env` ni `compose.yaml`: Testcontainers levanta sus propios PostgreSQL y Redis.

## Docker

| Comando | Qué hace |
|---|---|
| `./mvnw spring-boot:run` | Desarrollo: Spring Boot levanta PostgreSQL (`DB_PORT`, 5433) y Redis (`REDIS_PORT`, 6380) |
| `docker compose up -d postgres redis` | Solo la infraestructura, sin arrancar el backend |
| `docker compose --profile app up -d --build` | Backend completo en Docker (imagen de producción) en `APP_PORT` (8080) |
| `docker compose down -v` | Detiene todo y **borra** los datos de la base |

Para correr la imagen con datos demo usa `APP_PROFILE=dev` en el `.env`. Sobre una base vacía, el primer arranque con `APP_PROFILE=prod` necesita `APP_DDL_AUTO=update` y `ADMIN_BOOTSTRAP_EMAIL`/`ADMIN_BOOTSTRAP_PASSWORD`.

`DOCKER_COMPOSE_ENABLED=false` desactiva el arranque automático de contenedores (servidores, o si ya tienes PostgreSQL y Redis propios).

---

## Arquitectura

```
Frontend (front-fleetsync) ──REST /api/v1──► Spring Boot 4 (Java 21) ──► PostgreSQL 16
          ▲                                       │  (fuente de verdad)
          └──────── STOMP sobre WebSocket /ws ◄───┤
                                                  └──► Redis 7: rate limit, denylist JWT, caché de KPIs
                                                       y catálogo, última posición GPS, Pub/Sub, locks de jobs
Dispositivos GPS ──POST /api/v1/tracking/telemetry (X-Device-Key)──► backend
```

MVC por capas (controller → service → repository), DTOs, JWT + permisos por rol (`@PreAuthorize`), autorización por recurso para clientes (404 en recursos ajenos), `ProblemDetail` con códigos de negocio, jobs `@Scheduled` con lock en Redis y eventos de dominio publicados después del commit.

| Módulo | PRD |
|---|---|
| Autenticación, usuarios, roles y auditoría | PRD-01 |
| Clientes | PRD-02 |
| Flota y catálogo | PRD-03 |
| Monitoreo GPS | PRD-04 |
| Mantenimiento | PRD-05 |
| Contratos | PRD-06 |
| SLA | PRD-07 |
| Facturación y pagos | PRD-08 |
| Alertas y notificaciones | PRD-09 |
| Dashboard y reportes | PRD-10 |

## Documentación

- [`CLAUDE.md`](CLAUDE.md): reglas de negocio transversales, arquitectura, seguridad, tiempo real y Redis.
- [`docs/prd/`](docs/prd/): PRD por módulo (historias, reglas, API, pruebas) y estado final en `docs/prd/README.md` §8.
- [`docs/PLAN-IMPLEMENTACION.md`](docs/PLAN-IMPLEMENTACION.md): etapas y avance.
- [`docs/REVISION-CIERRE.md`](docs/REVISION-CIERRE.md): revisión de seguridad y calidad de la etapa 12.
