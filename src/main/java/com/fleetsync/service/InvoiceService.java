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

public interface InvoiceService {
    String INVOICE_HAS_PAYMENTS = "INVOICE_HAS_PAYMENTS";
    String INVALID_CONTRACT_STATUS = "INVALID_CONTRACT_STATUS";

    Invoice issueInitialInvoice(Contract contract);

    Optional<Invoice> issueClosingInvoice(Contract contract, List<Charge> charges);

    int issueDuePeriodInvoices(UUID contractId, LocalDate today);

    boolean markOverdueIfDue(UUID invoiceId, LocalDate today);

    boolean remindDueSoon(UUID invoiceId);

    PageResponse<InvoiceSummaryResponse> list(InvoiceFilter filter, Pageable pageable);

    InvoiceTotalsResponse totals(InvoiceFilter filter);

    InvoiceResponse get(UUID id);

    List<InvoiceSummaryResponse> forContract(UUID contractId);

    InvoiceResponse create(InvoiceCreateRequest request);

    InvoiceResponse voidInvoice(UUID id, String reason);
}
