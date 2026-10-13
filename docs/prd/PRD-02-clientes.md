# PRD-02 — Clientes y perfil del cliente

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Must |
| Depende de | PRD-01 |
| Tablas | `client` (+ lectura de `invoice`/`payment` para morosidad) |
| Mockups | Fig. 16 Tabla Clientes, "Mi perfil" (menú del portal, sin mockup) |

## 1. Resumen y problema
Los datos de los arrendatarios están dispersos y no se sabe con rapidez quién debe dinero. Este módulo centraliza a los clientes (personas y empresas), su documentación de conducir y su situación de deuda ("Al día" / "Moroso"), calculada a partir de las facturas.

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Ubicar a un cliente al instante | Búsqueda por nombre o documento < 300 ms con 10 000 clientes |
| Morosidad confiable | El indicador coincide 100 % con el saldo vencido de sus facturas |
| Evitar alquileres riesgosos | 0 solicitudes aceptadas de clientes MOROSO, BLOQUEADO o con licencia vencida |

## 3. Alcance
**Incluye**: alta de clientes por el personal (atención presencial), edición, bloqueo/inactivación, listado con búsqueda y estado de pago, ficha del cliente (contratos, facturas, saldo), perfil del propio cliente ("Mi perfil").
**Fuera de alcance**: validación del documento contra RENIEC/SUNAT, carga de imágenes de documentos, eliminación física de clientes.

## 4. Actores y permisos
| Actor | Permisos |
|---|---|
| ADMINISTRADOR, OPERADOR | `client.read`, `client.create`, `client.update`, `client.block` |
| FINANZAS | `client.read` |
| CLIENTE | Su propio perfil (solo autenticado) |

## 5. Historias de usuario

### HU-02-01 Listar y buscar clientes
Como personal quiero ver la tabla de clientes con su estado de pago para priorizar cobranzas.
- Columnas (Fig. 16): Cliente, Documento (`DNI 45678912`), Email, Teléfono, Estado de pago (`AL_DIA` / `MOROSO`), Estado del cliente (`ACTIVO` / `BLOQUEADO` / `INACTIVO`), saldo vencido.
- Búsqueda `q` por nombre o número de documento (parcial, sin distinguir mayúsculas). Filtros: `status`, `paymentStatus`, `clientType`.
- Paginado y ordenable por nombre, fecha de creación y saldo vencido.

### HU-02-02 Registrar cliente presencial
- Campos: tipo de cliente, tipo y número de documento, nombre o razón social, correo, teléfono, dirección, licencia (número y vencimiento), notas.
- Se crea **sin** `user_account`. Si luego el cliente se registra en la web con el mismo documento y correo, se vincula (HU-01-01).
- Unicidad: documento (tipo + número) y correo → 409 `DOCUMENT_ALREADY_EXISTS` / `EMAIL_ALREADY_EXISTS`.

### HU-02-03 Editar cliente
- Editables: nombre, correo, teléfono, dirección, licencia, notas. El documento solo lo cambia un ADMINISTRADOR (se audita).
- Si el cliente tiene cuenta, cambiar el correo del `client` **no** cambia el correo de login (son independientes); se muestra advertencia en el frontend.

### HU-02-04 Bloquear, desbloquear o inactivar
- `BLOQUEADO`: no puede solicitar ni recibir nuevos contratos; sus contratos vigentes siguen. Motivo obligatorio (se guarda en `notes` con fecha y en auditoría).
- `INACTIVO`: igual que bloqueado y además no aparece en búsquedas por defecto. Solo si no tiene contratos `PENDIENTE`, `ACTIVO` ni `VENCIDO` (422 `CLIENT_HAS_OPEN_CONTRACTS`).
- Si el cliente tiene cuenta, `BLOQUEADO`/`INACTIVO` **no** desactiva su login: puede seguir viendo sus contratos y facturas.

### HU-02-05 Ficha del cliente
- Datos del cliente, estado de pago, saldo total, saldo vencido, días máximos de atraso, contratos (con estado) y facturas (con saldo).

### HU-02-06 Mi perfil (CLIENTE)
- Ver y editar: teléfono, dirección, número y vencimiento de licencia. Nombre y documento solo lectura.
- Indicador `profileComplete` = tiene licencia con vencimiento ≥ hoy. Si falta, el portal muestra un aviso con enlace a "Mi perfil" antes de permitir "Alquilar".

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-02-01 | Formato de documento: DNI 8 dígitos; RUC 11 dígitos que empiezan con 10 o 20; CE 9–12 alfanumérico; PASAPORTE 6–12 alfanumérico. |
| RN-02-02 | RUC ⇒ `client_type = EMPRESA`; DNI ⇒ `PERSONA`. CE/PASAPORTE ⇒ `PERSONA`. |
| RN-02-03 | Estado de pago = `MOROSO` si existe al menos una factura del cliente con estado ≠ `ANULADA`, saldo > 0 y `due_date` < hoy; si no, `AL_DIA`. No se almacena (reemplaza a la vista `v_client_delinquency`). |
| RN-02-04 | Un cliente puede solicitar o recibir un contrato solo si: `status = ACTIVO`, estado de pago `AL_DIA` y licencia vigente hasta `end_date` del contrato. Lo verifica PRD-06 usando `ClientEligibilityService` de este módulo. |
| RN-02-05 | Un `client` tiene como máximo una `user_account` (`uq_client_user_account`). |
| RN-02-06 | Correo del cliente en minúsculas; teléfono con formato peruano opcional `+51` + 9 dígitos. |

## 7. Modelo de datos
`client(id UUID, user_account_id UUID NULL UNIQUE, client_type, document_type, document_number, full_name, email UNIQUE, phone, address, driver_license_number, driver_license_expiry, status, notes, created_at, updated_at)`

Enums: `ClientType { PERSONA, EMPRESA }`, `DocumentType { DNI, RUC, CE, PASAPORTE }`, `ClientStatus { ACTIVO, BLOQUEADO, INACTIVO }`, `ClientPaymentStatus { AL_DIA, MOROSO }` (calculado; no confundir con el estado del pago de PRD-08).

Proyección `InvoiceBalance` (saldo por factura) con una consulta JPQL agregada sobre `invoice` y `payment` para todos los clientes de la página (sin `N+1`); `ClientDelinquencyService` la resume en `ClientDelinquency(totalBalanceDue, overdueAmount, maxDaysOverdue, paymentStatus)`. El filtro `paymentStatus` y el orden por `overdueAmount` se resuelven en la BD con subconsultas.

## 8. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/clients` | `client.read` | HU-02-01. Params: `q`, `status`, `paymentStatus`, `clientType`, `page`, `size`, `sort` |
| `GET /api/v1/clients/{id}` | `client.read` | HU-02-05 |
| `POST /api/v1/clients` | `client.create` | HU-02-02 |
| `PUT /api/v1/clients/{id}` | `client.update` | HU-02-03 |
| `PATCH /api/v1/clients/{id}/status` | `client.block` | HU-02-04. Body `{ "status": "BLOQUEADO", "reason": "..." }` |
| `GET /api/v1/clients/{id}/contracts` | `client.read` + `contract.read` | Contratos del cliente |
| `GET /api/v1/clients/{id}/invoices` | `client.read` + `invoice.read` | Facturas con saldo |
| `GET /api/v1/me/client-profile` | autenticado (CLIENTE) | HU-02-06 |
| `PUT /api/v1/me/client-profile` | autenticado (CLIENTE) | HU-02-06 |

Ejemplo de ítem del listado:
```json
{
  "id": "…", "fullName": "Jorge Salas", "documentType": "DNI", "documentNumber": "40098712",
  "email": "jorge@mail.com", "phone": "998877665", "status": "ACTIVO",
  "paymentStatus": "MOROSO", "overdueAmount": 3580.00, "maxDaysOverdue": 90, "hasAccount": false
}
```

## 9. Frontend
| Pantalla | Ruta | Notas |
|---|---|---|
| Tabla Clientes (Fig. 16) | `/clientes` | Buscador + filtros; badge `Al día` (verde) / `Moroso` (rojo); acción "Nuevo cliente" |
| Ficha del cliente | `/clientes/:id` | Pestañas: Datos, Contratos, Facturas |
| Formulario cliente | diálogo | Validación del documento según tipo en tiempo real |
| Mi perfil | `/portal/perfil` | Aviso destacado si la licencia falta o está vencida |

## 10. Requisitos no funcionales
- Índices `idx_client_full_name`, `idx_client_status`, `uq_client_document`, `uq_client_email`.
- Los datos personales solo se devuelven a quien tenga `client.read` o al propio cliente.

## 11. Casos de prueba mínimos
1. Cliente con factura vencida con saldo → `MOROSO`; al pagarla completa → `AL_DIA`.
2. Factura vencida pero `ANULADA` → no cuenta para morosidad.
3. Crear cliente con DNI de 7 dígitos → 400.
4. Inactivar cliente con contrato `ACTIVO` → 422.
5. CLIENTE llama `GET /clients` → 403; `GET /me/client-profile` → 200 con sus datos.
6. FINANZAS intenta `POST /clients` → 403.

## 12. Implementación (etapa 5, 2026-10-08)
- Backend: `ClientService` (+ `ClientController` y `ClientProfileController`), `ClientDelinquencyService` (única definición de moroso, RN-02-03; la reutilizan PRD-08 y PRD-10), `ClientEligibilityService.requireEligible(clientId, endDate)` (RN-02-04, para PRD-06), `ClientMapper` y `Client.hasValidLicenseUntil(fecha)`.
- Frontend: `/clientes` (tabla Fig. 16 con filtros y orden por saldo vencido), `/clientes/:id` (ficha con resumen de deuda y pestañas Datos / Contratos / Facturas), diálogos de alta-edición y de estado, `/portal/perfil`. `AuthService.reloadCurrentUser()` refresca `profileComplete` tras guardar el perfil.
- Ajustes respecto a lo escrito arriba:
  - Sin filtro `status`, el listado omite a los clientes `INACTIVO` (HU-02-04 "no aparece en búsquedas por defecto"); con `status=INACTIVO` se listan.
  - Orden permitido: `fullName` (por defecto), `createdAt` y `overdueAmount`; otras propiedades se ignoran.
  - El motivo de estado es obligatorio (máx. 200) y se agrega a `notes` como `[aaaa-mm-dd] ESTADO: motivo`; si las notas superan 500 caracteres se descarta lo más antiguo. Pasar al mismo estado → 422 `INVALID_STATUS_TRANSITION`.
  - `/me/client-profile` exige el rol CLIENTE (`hasRole`); si la cuenta no tiene ficha de cliente responde 404. Los cambios de perfil se auditan.
  - Sin `contract.read` / `invoice.read`, la ficha oculta las pestañas correspondientes.
- Códigos de error: `DOCUMENT_ALREADY_EXISTS`, `EMAIL_ALREADY_EXISTS` (409); `DOCUMENT_CHANGE_NOT_ALLOWED`, `CLIENT_HAS_OPEN_CONTRACTS`, `INVALID_STATUS_TRANSITION` (422). Elegibilidad: `CLIENT_BLOCKED`, `CLIENT_DELINQUENT`, `CLIENT_PROFILE_INCOMPLETE` (422).

## 13. Decisiones abiertas
- Ninguna.
