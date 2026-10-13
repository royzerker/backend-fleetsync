package com.fleetsync.service.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.InvoiceItemType;
import com.fleetsync.service.billing.BillingCalculator.Charge;
import com.fleetsync.service.billing.BillingCalculator.Period;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** PRD-08 RN-08-03 / RN-08-05 y PRD-06 RN-06-04 / RN-06-06. */
class BillingCalculatorTest {

    private final BillingCalculator calculator = new BillingCalculator(properties());

    @Test
    void applyCharges_1680WithIgv_splitsSubtotalAndTax() {
        Invoice invoice = new Invoice();
        calculator.applyCharges(invoice, List.of(
                new Charge(InvoiceItemType.ALQUILER, "Alquiler 28 días", BigDecimal.ONE, new BigDecimal("1680.00"))));

        assertThat(invoice.getSubtotal()).isEqualByComparingTo("1423.73");
        assertThat(invoice.getTaxAmount()).isEqualByComparingTo("256.27");
        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("1680.00");
        assertThat(invoice.getSubtotal().add(invoice.getTaxAmount())).isEqualByComparingTo(invoice.getTotalAmount());
    }

    @Test
    void applyCharges_severalLinesWithQuantity_keepsTotalConsistent() {
        Invoice invoice = new Invoice();
        calculator.applyCharges(invoice, List.of(
                new Charge(InvoiceItemType.KILOMETRAJE_EXTRA, "300 km extra", new BigDecimal("300"), new BigDecimal("0.50")),
                new Charge(InvoiceItemType.PENALIDAD, "2 días de retraso", new BigDecimal("2"), new BigDecimal("60.00"))));

        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("270.00");
        assertThat(invoice.getItems()).hasSize(2);
        assertThat(invoice.getSubtotal().add(invoice.getTaxAmount())).isEqualByComparingTo("270.00");
    }

    @Test
    void rentalTotal_seedContract_59DaysAt60() {
        LocalDate start = LocalDate.of(2026, 8, 1);
        LocalDate end = LocalDate.of(2026, 9, 28);
        assertThat(BillingCalculator.rentalDays(start, end)).isEqualTo(59);
        assertThat(BillingCalculator.rentalTotal(new BigDecimal("60.00"), start, end)).isEqualByComparingTo("3540.00");
        assertThat(BillingCalculator.defaultFrequency(start, end)).isEqualTo(BillingFrequency.MENSUAL);
        assertThat(BillingCalculator.defaultFrequency(start, start.plusDays(29))).isEqualTo(BillingFrequency.UNICA);
    }

    @Test
    void periods_monthlyFromAugust1_areAugustAndTrimmedSeptember() {
        List<Period> periods = BillingCalculator.periods(BillingFrequency.MENSUAL,
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 9, 28));

        assertThat(periods).containsExactly(
                new Period(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31)),
                new Period(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 28)));
        assertThat(periods.get(0).days()).isEqualTo(31);
        assertThat(periods.get(1).days()).isEqualTo(28);
    }

    @Test
    void periods_weeklyAndBiweekly_coverTheWholeRangeWithoutGaps() {
        LocalDate start = LocalDate.of(2026, 10, 10);
        LocalDate end = LocalDate.of(2026, 11, 2);
        for (BillingFrequency frequency : List.of(BillingFrequency.SEMANAL, BillingFrequency.QUINCENAL)) {
            List<Period> periods = BillingCalculator.periods(frequency, start, end);
            assertThat(periods.getFirst().start()).isEqualTo(start);
            assertThat(periods.getLast().end()).isEqualTo(end);
            assertThat(periods.stream().mapToLong(Period::days).sum()).isEqualTo(BillingCalculator.rentalDays(start, end));
        }
        assertThat(BillingCalculator.periods(BillingFrequency.SEMANAL, start, end).getFirst().days()).isEqualTo(7);
        assertThat(BillingCalculator.periods(BillingFrequency.QUINCENAL, start, end).getFirst().days()).isEqualTo(15);
    }

    @Test
    void periods_monthlyFromJanuary31_clampsToEndOfFebruary() {
        List<Period> periods = BillingCalculator.periods(BillingFrequency.MENSUAL,
                LocalDate.of(2027, 1, 31), LocalDate.of(2027, 3, 30));
        assertThat(periods.getFirst().end()).isEqualTo(LocalDate.of(2027, 2, 27));
        assertThat(periods.get(1).start()).isEqualTo(LocalDate.of(2027, 2, 28));
    }

    private static FleetsyncProperties properties() {
        FleetsyncProperties properties = mock(FleetsyncProperties.class);
        when(properties.billing()).thenReturn(new FleetsyncProperties.Billing(new BigDecimal("0.18"), 7));
        return properties;
    }
}
