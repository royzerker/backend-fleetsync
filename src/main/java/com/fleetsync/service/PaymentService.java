package com.fleetsync.service;

import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.BillingRequests.PaymentCreateRequest;
import com.fleetsync.dto.request.BillingRequests.PaymentFilter;
import com.fleetsync.dto.response.BillingResponses.PaymentResponse;
import com.fleetsync.dto.response.PageResponse;

/** Registro y anulación de pagos (PRD-08 HU-08-06, 08-07 y 08-09). */
public interface PaymentService {

    String PAYMENT_EXCEEDS_BALANCE = "PAYMENT_EXCEEDS_BALANCE";
    String INVOICE_NOT_PAYABLE = "INVOICE_NOT_PAYABLE";
    String INVALID_PAYMENT_DATE = "INVALID_PAYMENT_DATE";
    String OPERATION_REFERENCE_REQUIRED = "OPERATION_REFERENCE_REQUIRED";

    PageResponse<PaymentResponse> list(PaymentFilter filter, Pageable pageable);

    PaymentResponse get(UUID id);

    PaymentResponse register(PaymentCreateRequest request);

    PaymentResponse voidPayment(UUID id, String reason);
}
