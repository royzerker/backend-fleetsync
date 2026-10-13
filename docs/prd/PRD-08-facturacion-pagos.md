# PRD-08 — Facturación, pagos y cuentas por cobrar

| Campo | Valor |
|---|---|
| Estado | Aprobado para implementación |
| Versión | 1.0 — 2026-10-08 |
| Prioridad | Must |
| Depende de | PRD-06 (y PRD-07 para descuentos) |
| Tablas | `invoice`, `invoice_item`, `payment` |
| Mockups | Fig. 18 Registrar pagos; "Facturas / CxC" y "Registrar pago" en Fig. 4; "Próximo pago" en Fig. 9 |

## 1. Resumen y problema
Los pagos se anotan en papel y no se sabe cuánto debe cada cliente. Este módulo emite automáticamente los comprobantes de cada contrato, registra los pagos recibidos (efectivo, transferencia, Yape, Plin...), calcula saldos y detecta facturas vencidas, alimentando la morosidad (PRD-02) y los reportes (PRD-10).

## 2. Objetivos y métricas
| Objetivo | Métrica |
|---|---|
| Facturación sin olvidos | 100 % de periodos de contratos activos facturados el día de inicio del periodo |
| Saldos exactos | Saldo = total − pagos registrados, verificado por prueba en cada operación |
| Cobranza oportuna | Tasa de morosidad (PRD-10) visible a diario |
| Registro rápido | Registrar un pago en < 30 s (formulario con contrato → factura → monto prellenado) |

## 3. Alcance
**Incluye**: emisión automática (inicial, periódica, de cierre), facturas manuales de cargos adicionales, anulación de facturas sin pagos, registro y anulación de pagos, recálculo de estado, marcado de vencidas, cuentas por cobrar, consulta del cliente.
**Fuera de alcance**: facturación electrónica SUNAT (los comprobantes son internos), notas de crédito, moneda USD, pagos en línea (D-11), devolución de garantías, envío de comprobantes por correo.

## 4. Actores y permisos
| Actor | Permisos |
|---|---|
| FINANZAS, ADMINISTRADOR | `invoice.read`, `invoice.create`, `invoice.void`, `payment.read`, `payment.create`, `payment.void` |
| OPERADOR | `invoice.read`, `payment.read` |
| CLIENTE | `invoice.read`, `payment.read` (solo propios) |

## 5. Historias de usuario

### HU-08-01 Factura inicial (automática)
Disparada por la entrega del vehículo (PRD-06 HU-06-04), en la misma transacción.
- `UNICA`: una factura por `total_amount` del contrato, periodo = `start_date` … `end_date`.
- `SEMANAL` / `QUINCENAL` / `MENSUAL`: factura del primer periodo (RN-08-03).

### HU-08-02 Facturas periódicas (job)
- Diario 00:20 America/Lima: para cada contrato `ACTIVO` con frecuencia periódica, si hoy es el inicio de un nuevo periodo dentro de `end_date`, emitir su factura. Incluye descuentos SLA pendientes (PRD-07).
- Idempotente: no emitir dos facturas con el mismo (`contract_id`, `billing_period_start`).
- No se emiten periodos posteriores a `end_date` (el retraso se cobra como `PENALIDAD` al devolver).

### HU-08-03 Factura de cierre (automática)
Disparada por la devolución o terminación anticipada (PRD-06), si hay cargos (RN-06-08): líneas `KILOMETRAJE_EXTRA`, `PENALIDAD`, `COMBUSTIBLE`, `DANIO` y descuentos SLA pendientes.

### HU-08-04 Factura manual
- Finanzas emite una factura para un contrato (cualquier estado excepto `PENDIENTE`) con una o más líneas (`item_type`, descripción, cantidad, precio unitario con IGV incluido). Uso: reemplazar una factura anulada, cargos acordados aparte.

### HU-08-05 Anular factura
- Solo si no tiene pagos `REGISTRADO` (si los tiene, primero anularlos) → 422 `INVOICE_HAS_PAYMENTS`. Motivo obligatorio (en `notes` + auditoría). Estado `ANULADA` (final). No libera el correlativo.

### HU-08-06 Registrar pago (Fig. 18)
- Selección: contrato (búsqueda por número o cliente) → factura con saldo (muestra `#889 – Saldo S/ 450.00`).
- Campos: monto (prellenado con el saldo), método, fecha de pago, referencia de operación, notas. `receipt_number` se genera automáticamente (`REC-00235`) y se muestra al confirmar.
- En una transacción con la factura bloqueada: crea `payment` (`registered_by_user_id` = usuario autenticado), recalcula el estado de la factura (RN-08-06), audita.
- Notifica al dashboard (`/topic/dashboard.kpis`).

### HU-08-07 Anular pago
- Motivo obligatorio. `status = ANULADO`, `voided_at`, `voided_reason`. Recalcula el estado de la factura (puede volver a `PARCIAL`, `PENDIENTE` o `VENCIDA`). El pago se conserva para auditoría.

### HU-08-08 Facturas y cuentas por cobrar
- Listado: número (`B001-00000889`), contrato, cliente, emisión, vencimiento, total, pagado, saldo, días de atraso, estado.
- Filtros: estado, cliente, contrato, rango de emisión, "solo con saldo", "solo vencidas". Totales del filtro (facturado, cobrado, saldo).
- Detalle: cabecera, líneas, pagos (incluidos anulados, tachados) y acciones.

### HU-08-09 Pagos
- Listado de pagos con filtros por fecha, método, estado, cliente, usuario que registró.

### HU-08-10 Mis facturas (CLIENTE)
- En el portal: facturas propias con saldo y vencimiento, detalle con líneas y pagos registrados. "Próximo pago" en el inicio = saldo de la factura con saldo y `due_date` más cercana.

### HU-08-11 Vencimiento de facturas (job)
- Diario 00:30: facturas `PENDIENTE` o `PARCIAL` con `due_date` < hoy → `VENCIDA` + alerta `FACTURA_VENCIDA` (PRD-09).
- `INVOICE_DUE_ALERT_DAYS` antes de `due_date` → alerta `FACTURA_POR_VENCER`.

## 6. Reglas de negocio
| ID | Regla |
|---|---|
| RN-08-01 | Tipo de comprobante: `FACTURA` (serie `F001`) si el cliente es `EMPRESA` (RUC); `BOLETA` (serie `B001`) en otro caso. `NOTA_CREDITO` fuera de alcance. |
| RN-08-02 | Correlativo por serie desde secuencias PostgreSQL (`invoice_seq_b001`, `invoice_seq_f001`). Número visible = `serie-LPAD(correlativo, 8, '0')`. |
| RN-08-03 | Periodos anclados a `start_date`: `SEMANAL` 7 días, `QUINCENAL` 15 días, `MENSUAL` mismo día del mes siguiente − 1. El último periodo se recorta a `end_date`. Monto del periodo = días del periodo × `daily_rate`. |
| RN-08-04 | `issue_date` = hoy; `due_date` = `issue_date` + `INVOICE_DUE_DAYS` (por defecto 7). |
| RN-08-05 | Importes con IGV incluido (`IGV_RATE`, 0.18). Por línea: `unit_price` neto = round(precio con IGV / 1.18, 2); `line_total = round(quantity × unit_price, 2)` (calculado en Java). `subtotal = Σ line_total`; `total_amount = Σ importes con IGV`; `tax_amount = total_amount − subtotal`. Siempre `total_amount = subtotal + tax_amount`. |
| RN-08-06 | Estado de la factura tras cada pago o anulación: pagado = Σ pagos `REGISTRADO`. Si pagado ≥ total → `PAGADA`; si no, si `due_date` < hoy → `VENCIDA`; si no, pagado > 0 → `PARCIAL`; si no → `PENDIENTE`. `ANULADA` nunca cambia. |
| RN-08-07 | Monto del pago > 0 y ≤ saldo actual → si no, 422 `PAYMENT_EXCEEDS_BALANCE`. No se registran pagos en facturas `ANULADA` o `PAGADA`. |
| RN-08-08 | `payment_date` entre `issue_date` de la factura y hoy. `operation_reference` obligatorio para `TRANSFERENCIA`, `DEPOSITO`, `YAPE`, `PLIN`. |
| RN-08-09 | Descuento SLA: línea `DESCUENTO` con precio negativo; el `subtotal` de la factura nunca queda < 0. Implementado (etapa 10): un descuento que no entra completo no se fracciona y queda pendiente para la siguiente factura (ver PRD-07 §12). |
| RN-08-10 | `receipt_number` = `REC-` + correlativo de 5+ dígitos de `payment_receipt_seq`. Único. |
| RN-08-11 | Moneda siempre `PEN`. |
| RN-08-12 | Saldo e indicadores se calculan con consultas agregadas (reemplazan `v_invoice_balance` y `v_revenue_by_month`); no se almacenan. |

## 7. Modelo de datos
`invoice(id UUID, contract_id, document_type, series, sequence_number, issue_date, due_date, billing_period_start, billing_period_end, subtotal, tax_amount, total_amount, currency, status, notes, version, created_at, updated_at)` — `@Version`.
`invoice_item(id UUID, invoice_id, item_type, description, quantity, unit_price, line_total)`.
`payment(id UUID, invoice_id, amount, payment_date, payment_method, receipt_number, operation_reference, status, registered_by_user_id, voided_reason, voided_at, notes, created_at)`.
Enums: `InvoiceDocumentType { FACTURA, BOLETA, NOTA_CREDITO }`, `InvoiceStatus { PENDIENTE, PARCIAL, PAGADA, VENCIDA, ANULADA }`, `InvoiceItemType { ALQUILER, KILOMETRAJE_EXTRA, COMBUSTIBLE, DANIO, PENALIDAD, DESCUENTO, OTRO }`, `PaymentMethod { EFECTIVO, TRANSFERENCIA, TARJETA, YAPE, PLIN, DEPOSITO }`, `PaymentStatus { REGISTRADO, ANULADO }` (distinto de `ClientPaymentStatus` de PRD-02).
Relación `Invoice → InvoiceItem`: `@OneToMany(mappedBy, cascade = PERSIST, orphanRemoval = false)` justificada porque las líneas se crean siempre junto con la factura y no se editan después.
Proyección `InvoiceBalanceProjection(invoiceId, invoiceNumber, contractId, clientId, totalAmount, paidAmount, balanceDue, daysOverdue, status)`.

## 8. API REST
| Método y ruta | Permiso | Descripción |
|---|---|---|
| `GET /api/v1/invoices` | `invoice.read` | HU-08-08 (CLIENTE: solo propias) |
| `GET /api/v1/invoices/{id}` | `invoice.read` | Detalle con líneas y pagos |
| `POST /api/v1/invoices` | `invoice.create` | HU-08-04 |
| `POST /api/v1/invoices/{id}/void` | `invoice.void` | HU-08-05. Body `{ reason }` |
| `GET /api/v1/contracts/{id}/invoices` | `invoice.read` | Facturas de un contrato (selector de Fig. 18) |
| `GET /api/v1/payments` | `payment.read` | HU-08-09 (CLIENTE: solo propios) |
| `GET /api/v1/payments/{id}` | `payment.read` | |
| `POST /api/v1/payments` | `payment.create` | HU-08-06. Body `{ invoiceId, amount, paymentDate, paymentMethod, operationReference, notes }` |
| `POST /api/v1/payments/{id}/void` | `payment.void` | HU-08-07. Body `{ reason }` |
| `GET /api/v1/invoices/summary` | `invoice.read` | Totales para la cabecera de CxC |

## 9. Jobs
`PeriodicInvoiceJob` (00:20) y `InvoiceOverdueJob` (00:30), ambos idempotentes y con lock Redis (ver PRD-09).

## 10. Frontend
| Pantalla | Ruta |
|---|---|
| Facturas / CxC | `/facturacion/facturas` |
| Detalle de factura | `/facturacion/facturas/:id` |
| Registrar pago (Fig. 18) | `/facturacion/pagos/nuevo` (también desde el detalle de factura con la factura preseleccionada) |
| Pagos | `/facturacion/pagos` |
| Mis facturas (cliente) | `/portal/facturas` |

Formato de moneda `S/ 1,680.00` (pipe compartido). Badges: PENDIENTE gris, PARCIAL ámbar, PAGADA verde, VENCIDA rojo, ANULADA tachado.

## 11. Requisitos no funcionales
- Registro de pago con `PESSIMISTIC_WRITE` sobre la factura: dos pagos simultáneos que juntos exceden el saldo → solo uno pasa.
- Toda operación de factura y pago se audita.

## 12. Casos de prueba mínimos (incluye datos del seed)
1. Factura de S/ 1 680.00 con IGV 18 % → subtotal 1 423.73, IGV 256.27.
2. Pago de 1 230.00 → `PARCIAL`, saldo 450.00. Pago de 450.00 → `PAGADA`.
3. Pago de 500.00 con saldo 450.00 → 422.
4. Anular el pago de 450.00 → vuelve a `PARCIAL` (o `VENCIDA` si `due_date` pasó).
5. Factura de S/ 5 580.00 con pago de 2 000.00 y `due_date` pasada → `VENCIDA`, saldo 3 580.00, cliente `MOROSO`.
6. Contrato `MENSUAL` del 01/08 al 28/09 → periodos 01/08–31/08 (31 días) y 01/09–28/09 (28 días); el job no emite el segundo dos veces.
7. Anular factura con pagos → 422.
8. Cliente de tipo EMPRESA → `FACTURA` serie `F001`.
9. CLIENTE consulta factura de otro cliente → 404.

## 13. Implementación (etapa 8, 2026-10-08)
- Backend: `InvoiceService`, `PaymentService`, `BillingController`, `BillingCalculator` (RN-08-03/05), `InvoiceStatusRules` (RN-08-06), `PeriodicInvoiceJob` (`periodic-invoice`) e `InvoiceOverdueJob` (`invoice-overdue`), evento `DashboardKpisChangedEvent` → `/topic/dashboard.kpis`.
- Frontend: `/facturacion/facturas` (totales del filtro, filtros Todas / Con saldo / Vencidas), `/facturacion/facturas/:id`, `/facturacion/pagos/nuevo` (Fig. 18; `?factura=<id>` la preselecciona), `/facturacion/pagos`, `/portal/facturas` y `/portal/facturas/:id`.
- Ajustes respecto a lo escrito arriba:
  - La facturación periódica emite también los periodos atrasados no facturados (si el job no corrió algún día); la idempotencia es por (`contract_id`, `billing_period_start`) en cualquier estado.
  - La factura manual de HU-08-04 tiene API (`POST /invoices`) pero aún no pantalla.
  - Otros códigos: `INVOICE_NOT_PAYABLE`, `INVALID_PAYMENT_DATE`, `OPERATION_REFERENCE_REQUIRED`, `INVALID_CONTRACT_STATUS` (422).
  - `GET /invoices/summary` devuelve `{ count, billed, collected, balance, overdueBalance }` con los mismos filtros que el listado (`q`, `status`, `clientId`, `contractId`, `from`, `to`, `withBalance`, `overdueOnly`).
  - Recibos `REC-` con 5 dígitos mínimo (`REC-01000`…).
- Pruebas: `ContractBillingIT` (casos 1–9 de §12 con los datos del seed) y `BillingCalculatorTest` (casos 1 y 6).

## 14. Decisiones abiertas
- Facturación electrónica SUNAT: fuera de alcance; los comprobantes son internos.
