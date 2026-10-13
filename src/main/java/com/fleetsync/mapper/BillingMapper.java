package com.fleetsync.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.BillingResponses.InvoiceItemResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceResponse;
import com.fleetsync.dto.response.BillingResponses.InvoiceSummaryResponse;
import com.fleetsync.dto.response.BillingResponses.PaymentResponse;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.InvoiceItem;
import com.fleetsync.entity.Payment;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.repository.projection.InvoiceBalance;

/** Conversión de facturas y pagos. El saldo llega calculado ({@link InvoiceBalance}), nunca se guarda. */
@Component
public class BillingMapper {

    /** Requiere contrato y cliente cargados. */
    public InvoiceSummaryResponse toSummary(Invoice invoice, InvoiceBalance balance, LocalDate today) {
        Client client = invoice.getContract().getClient();
        return new InvoiceSummaryResponse(
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getDocumentType(),
                invoice.getContract().getId(),
                invoice.getContract().getContractNumber(),
                client.getId(),
                client.getFullName(),
                invoice.getIssueDate(),
                invoice.getDueDate(),
                invoice.getTotalAmount(),
                paid(balance),
                balanceDue(invoice, balance),
                balance != null ? balance.daysOverdue(today) : 0,
                invoice.getStatus());
    }

    /** Requiere contrato, cliente y líneas cargados. */
    public InvoiceResponse toResponse(Invoice invoice, InvoiceBalance balance, List<Payment> payments, LocalDate today) {
        Client client = invoice.getContract().getClient();
        return new InvoiceResponse(
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getDocumentType(),
                invoice.getContract().getId(),
                invoice.getContract().getContractNumber(),
                client.getId(),
                client.getFullName(),
                client.getDocumentType() + " " + client.getDocumentNumber(),
                invoice.getIssueDate(),
                invoice.getDueDate(),
                invoice.getBillingPeriodStart(),
                invoice.getBillingPeriodEnd(),
                invoice.getSubtotal(),
                invoice.getTaxAmount(),
                invoice.getTotalAmount(),
                paid(balance),
                balanceDue(invoice, balance),
                balance != null ? balance.daysOverdue(today) : 0,
                invoice.getStatus(),
                invoice.getNotes(),
                invoice.getItems().stream().map(BillingMapper::toResponse).toList(),
                payments.stream().map(p -> toResponse(p, invoice)).toList(),
                invoice.getCreatedAt());
    }

    /** Requiere factura, contrato, cliente y usuario que registró cargados. */
    public PaymentResponse toResponse(Payment payment) {
        return toResponse(payment, payment.getInvoice());
    }

    private PaymentResponse toResponse(Payment payment, Invoice invoice) {
        return new PaymentResponse(
                payment.getId(),
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getContract().getContractNumber(),
                invoice.getContract().getClient().getFullName(),
                payment.getAmount(),
                payment.getPaymentDate(),
                payment.getPaymentMethod(),
                payment.getReceiptNumber(),
                payment.getOperationReference(),
                payment.getStatus(),
                payment.getRegisteredBy().getFullName(),
                payment.getVoidedReason(),
                payment.getVoidedAt(),
                payment.getNotes(),
                payment.getCreatedAt());
    }

    private static InvoiceItemResponse toResponse(InvoiceItem item) {
        return new InvoiceItemResponse(item.getId(), item.getItemType(), item.getDescription(), item.getQuantity(),
                item.getUnitPrice(), item.getLineTotal());
    }

    private static BigDecimal paid(InvoiceBalance balance) {
        return balance != null ? balance.paidAmount() : BigDecimal.ZERO;
    }

    /** Una factura anulada no tiene saldo exigible. */
    private static BigDecimal balanceDue(Invoice invoice, InvoiceBalance balance) {
        if (invoice.getStatus() == InvoiceStatus.ANULADA) {
            return BigDecimal.ZERO;
        }
        return balance != null ? balance.balanceDue() : invoice.getTotalAmount();
    }
}
