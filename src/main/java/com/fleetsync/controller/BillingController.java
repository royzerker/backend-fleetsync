package com.fleetsync.controller;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.BillingRequests.InvoiceCreateRequest;
import com.fleetsync.dto.request.BillingRequests.InvoiceFilter;
import com.fleetsync.dto.request.BillingRequests.PaymentCreateRequest;
import com.fleetsync.dto.request.BillingRequests.PaymentFilter;
import com.fleetsync.dto.request.ContractRequests.ReasonRequest;
import com.fleetsync.dto.response.BillingResponses.InvoiceResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceSummaryResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceTotalsResponse;
import com.fleetsync.dto.response.BillingResponses.PaymentResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.PaymentStatus;
import com.fleetsync.service.InvoiceService;
import com.fleetsync.service.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Facturas, cuentas por cobrar y pagos (PRD-08). CLIENTE: solo los suyos (404 si es ajeno). */
@Tag(name = "Facturación")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BillingController {

    private final InvoiceService invoiceService;
    private final PaymentService paymentService;

    // ------------------------------------------------------------------ facturas

    @Operation(summary = "Listar facturas / CxC", description = """
            Permiso: invoice.read. `q`: número, contrato, cliente o documento. `from`/`to` sobre la emisión.""")
    @PreAuthorize("hasAuthority('invoice.read')")
    @GetMapping("/invoices")
    public PageResponse<InvoiceSummaryResponse> listInvoices(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) UUID contractId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean withBalance,
            @RequestParam(defaultValue = "false") boolean overdueOnly,
            @PageableDefault(size = 20, sort = { "issueDate", "sequenceNumber" }, direction = Sort.Direction.DESC) Pageable pageable) {
        return invoiceService.list(new InvoiceFilter(q, status, clientId, contractId, from, to, withBalance, overdueOnly),
                pageable);
    }

    @Operation(summary = "Totales de CxC", description = "Permiso: invoice.read. Mismos filtros que el listado.")
    @PreAuthorize("hasAuthority('invoice.read')")
    @GetMapping("/invoices/summary")
    public InvoiceTotalsResponse invoiceTotals(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) UUID contractId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean withBalance,
            @RequestParam(defaultValue = "false") boolean overdueOnly) {
        return invoiceService.totals(new InvoiceFilter(q, status, clientId, contractId, from, to, withBalance, overdueOnly));
    }

    @Operation(summary = "Ver factura", description = "Permiso: invoice.read. Incluye líneas y pagos.")
    @PreAuthorize("hasAuthority('invoice.read')")
    @GetMapping("/invoices/{id}")
    public InvoiceResponse getInvoice(@PathVariable UUID id) {
        return invoiceService.get(id);
    }

    @Operation(summary = "Emitir factura manual", description = "Permiso: invoice.create. Precios con IGV incluido.")
    @PreAuthorize("hasAuthority('invoice.create')")
    @PostMapping("/invoices")
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceResponse createInvoice(@Valid @RequestBody InvoiceCreateRequest request) {
        return invoiceService.create(request);
    }

    @Operation(summary = "Anular factura", description = "Permiso: invoice.void. Solo sin pagos registrados.")
    @PreAuthorize("hasAuthority('invoice.void')")
    @PostMapping("/invoices/{id}/void")
    public InvoiceResponse voidInvoice(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return invoiceService.voidInvoice(id, request.reason());
    }

    // ------------------------------------------------------------------ pagos

    @Operation(summary = "Listar pagos", description = "Permiso: payment.read. `q`: recibo, contrato o cliente.")
    @PreAuthorize("hasAuthority('payment.read')")
    @GetMapping("/payments")
    public PageResponse<PaymentResponse> listPayments(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) PaymentMethod method,
            @RequestParam(required = false) UUID clientId,
            @RequestParam(required = false) UUID invoiceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = { "paymentDate", "createdAt" }, direction = Sort.Direction.DESC) Pageable pageable) {
        return paymentService.list(new PaymentFilter(q, status, method, clientId, invoiceId, from, to), pageable);
    }

    @Operation(summary = "Ver pago", description = "Permiso: payment.read.")
    @PreAuthorize("hasAuthority('payment.read')")
    @GetMapping("/payments/{id}")
    public PaymentResponse getPayment(@PathVariable UUID id) {
        return paymentService.get(id);
    }

    @Operation(summary = "Registrar pago", description = "Permiso: payment.create. Monto ≤ saldo; genera el N° de recibo.")
    @PreAuthorize("hasAuthority('payment.create')")
    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse registerPayment(@Valid @RequestBody PaymentCreateRequest request) {
        return paymentService.register(request);
    }

    @Operation(summary = "Anular pago", description = "Permiso: payment.void. Motivo obligatorio; recalcula la factura.")
    @PreAuthorize("hasAuthority('payment.void')")
    @PostMapping("/payments/{id}/void")
    public PaymentResponse voidPayment(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return paymentService.voidPayment(id, request.reason());
    }
}
