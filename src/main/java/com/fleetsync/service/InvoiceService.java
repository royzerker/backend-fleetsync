package com.fleetsync.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.BillingRequests.InvoiceCreateRequest;
import com.fleetsync.dto.request.BillingRequests.InvoiceFilter;
import com.fleetsync.dto.response.BillingResponses.InvoiceResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceSummaryResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceTotalsResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Invoice;
import com.fleetsync.service.billing.BillingCalculator.Charge;

/** Facturas y cuentas por cobrar (PRD-08). */
public interface InvoiceService {

    String INVOICE_HAS_PAYMENTS = "INVOICE_HAS_PAYMENTS";
    String INVALID_CONTRACT_STATUS = "INVALID_CONTRACT_STATUS";

    // ------------------------------------------------------------------ emisión automática (transacción del llamador)

    /** Primera factura al entregar el vehículo (HU-08-01): total o primer periodo. */
    Invoice issueInitialInvoice(Contract contract);

    /** Factura de cierre si hay cargos (HU-08-03); vacío si no hay cargos. */
    Optional<Invoice> issueClosingInvoice(Contract contract, List<Charge> charges);

    /**
     * Emite las facturas de los periodos ya iniciados y aún no facturados de un
     * contrato ACTIVO (HU-08-02, idempotente). Transacción propia.
     *
     * @return cantidad de facturas emitidas
     */
    int issueDuePeriodInvoices(UUID contractId, LocalDate today);

    /**
     * HU-08-11: PENDIENTE/PARCIAL con {@code due_date} pasada → VENCIDA + alerta
     * {@code FACTURA_VENCIDA} (CRITICA si lleva más de 30 días). Transacción propia.
     *
     * @return true si la factura cambió a VENCIDA
     */
    boolean markOverdueIfDue(UUID invoiceId, LocalDate today);

    /** Alerta {@code FACTURA_POR_VENCER} (idempotente por factura y vencimiento). Transacción propia. */
    boolean remindDueSoon(UUID invoiceId);

    // ------------------------------------------------------------------ API

    PageResponse<InvoiceSummaryResponse> list(InvoiceFilter filter, Pageable pageable);

    InvoiceTotalsResponse totals(InvoiceFilter filter);

    InvoiceResponse get(UUID id);

    List<InvoiceSummaryResponse> forContract(UUID contractId);

    InvoiceResponse create(InvoiceCreateRequest request);

    InvoiceResponse voidInvoice(UUID id, String reason);
}
