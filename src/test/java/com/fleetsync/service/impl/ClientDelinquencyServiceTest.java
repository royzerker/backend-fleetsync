package com.fleetsync.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fleetsync.entity.enums.ClientPaymentStatus;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.projection.InvoiceBalance;
import com.fleetsync.service.ClientDelinquencyService;

/** RN-02-03: cálculo de morosidad a partir de los saldos de factura. */
class ClientDelinquencyServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 8);

    private final ClientDelinquencyService service = new ClientDelinquencyService(mock(InvoiceRepository.class),
            Clock.fixed(TODAY.atStartOfDay(ZoneId.of("America/Lima")).toInstant(), ZoneId.of("America/Lima")));

    @Test
    void summarize_withoutInvoices_isAlDia() {
        var result = service.summarize(List.of(), TODAY);
        assertThat(result.paymentStatus()).isEqualTo(ClientPaymentStatus.AL_DIA);
        assertThat(result.totalBalanceDue()).isZero();
    }

    @Test
    void summarize_overdueWithBalance_isMorosoWithAmountsAndDays() {
        var result = service.summarize(List.of(
                invoice("1000.00", "400.00", TODAY.minusDays(10), InvoiceStatus.VENCIDA),
                invoice("500.00", "0", TODAY.minusDays(3), InvoiceStatus.VENCIDA),
                invoice("300.00", "0", TODAY.plusDays(5), InvoiceStatus.PENDIENTE)), TODAY);

        assertThat(result.paymentStatus()).isEqualTo(ClientPaymentStatus.MOROSO);
        assertThat(result.overdueAmount()).isEqualByComparingTo("1100.00");
        assertThat(result.totalBalanceDue()).isEqualByComparingTo("1400.00");
        assertThat(result.maxDaysOverdue()).isEqualTo(10);
    }

    @Test
    void summarize_annulledOrPaidOrDueToday_isAlDia() {
        var result = service.summarize(List.of(
                invoice("800.00", "0", TODAY.minusDays(30), InvoiceStatus.ANULADA),
                invoice("200.00", "200.00", TODAY.minusDays(30), InvoiceStatus.PAGADA),
                invoice("150.00", "0", TODAY, InvoiceStatus.PENDIENTE)), TODAY);

        assertThat(result.paymentStatus()).isEqualTo(ClientPaymentStatus.AL_DIA);
        assertThat(result.overdueAmount()).isZero();
        assertThat(result.totalBalanceDue()).isEqualByComparingTo("150.00");
    }

    @Test
    void appendNote_exceedingLimit_keepsMostRecentText() {
        String notes = ClientServiceImpl.appendNote("x".repeat(495), "[2026-10-08] BLOQUEADO: deuda");
        assertThat(notes).hasSize(500).endsWith("BLOQUEADO: deuda");
        assertThat(ClientServiceImpl.appendNote(null, "nota")).isEqualTo("nota");
    }

    private static InvoiceBalance invoice(String total, String paid, LocalDate due, InvoiceStatus status) {
        return new InvoiceBalance(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "CTR-1", "B001", 1,
                due.minusDays(15), due, new BigDecimal(total), new BigDecimal(paid), status);
    }
}
