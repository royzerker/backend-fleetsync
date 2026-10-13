package com.fleetsync.service.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.InvoiceItem;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.InvoiceItemType;

/**
 * Reglas de cálculo de facturación (PRD-08 RN-08-03 y RN-08-05, CLAUDE.md §1.4).
 * Todos los precios de entrada incluyen IGV; las líneas guardan el precio neto.
 */
@Component
public class BillingCalculator {

    private static final int SCALE = 2;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    private final BigDecimal igvFactor;

    public BillingCalculator(FleetsyncProperties properties) {
        this.igvFactor = BigDecimal.ONE.add(properties.billing().igvRate());
    }

    /** Periodo de facturación [inicio, fin], ambos días incluidos. */
    public record Period(LocalDate start, LocalDate end) {

        public long days() {
            return rentalDays(start, end);
        }
    }

    /** Línea a facturar con su importe IGV incluido. */
    public record Charge(InvoiceItemType type, String description, BigDecimal quantity, BigDecimal unitPriceWithTax) {

        public BigDecimal grossAmount() {
            return quantity.multiply(unitPriceWithTax).setScale(SCALE, ROUNDING);
        }
    }

    /** Días de alquiler: ambos extremos cuentan (CLAUDE.md §1.4). */
    public static long rentalDays(LocalDate start, LocalDate end) {
        return ChronoUnit.DAYS.between(start, end) + 1;
    }

    public static BigDecimal rentalTotal(BigDecimal dailyRate, LocalDate start, LocalDate end) {
        return dailyRate.multiply(BigDecimal.valueOf(rentalDays(start, end))).setScale(SCALE, ROUNDING);
    }

    /** RN-06-06: UNICA hasta 30 días, MENSUAL si es más largo. */
    public static BillingFrequency defaultFrequency(LocalDate start, LocalDate end) {
        return rentalDays(start, end) <= 30 ? BillingFrequency.UNICA : BillingFrequency.MENSUAL;
    }

    /**
     * Periodos anclados a {@code start}: SEMANAL 7 días, QUINCENAL 15, MENSUAL hasta el
     * mismo día del mes siguiente − 1; el último se recorta a {@code end} (RN-08-03).
     */
    public static List<Period> periods(BillingFrequency frequency, LocalDate start, LocalDate end) {
        if (frequency == BillingFrequency.UNICA) {
            return List.of(new Period(start, end));
        }
        List<Period> periods = new ArrayList<>();
        LocalDate periodStart = start;
        int index = 1;
        while (!periodStart.isAfter(end)) {
            LocalDate next = switch (frequency) {
                case SEMANAL -> start.plusDays(7L * index);
                case QUINCENAL -> start.plusDays(15L * index);
                case MENSUAL -> start.plusMonths(index);
                case UNICA -> throw new IllegalStateException();
            };
            LocalDate periodEnd = next.minusDays(1).isAfter(end) ? end : next.minusDays(1);
            periods.add(new Period(periodStart, periodEnd));
            periodStart = periodEnd.plusDays(1);
            index++;
        }
        return periods;
    }

    /** Precio neto (sin IGV) de un importe con IGV incluido. */
    public BigDecimal net(BigDecimal grossAmount) {
        return grossAmount.divide(igvFactor, SCALE, ROUNDING);
    }

    /**
     * Agrega las líneas y fija subtotal, IGV y total (RN-08-05): {@code unit_price}
     * neto por línea, {@code subtotal = Σ line_total}, {@code total = Σ importes con
     * IGV} y {@code tax = total − subtotal}.
     */
    public void applyCharges(Invoice invoice, List<Charge> charges) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        for (Charge charge : charges) {
            InvoiceItem item = new InvoiceItem();
            item.setItemType(charge.type());
            item.setDescription(charge.description());
            item.setQuantity(charge.quantity().setScale(SCALE, ROUNDING));
            item.setUnitPrice(net(charge.unitPriceWithTax()));
            invoice.addItem(item);
            subtotal = subtotal.add(item.getQuantity().multiply(item.getUnitPrice()).setScale(SCALE, ROUNDING));
            total = total.add(charge.grossAmount());
        }
        invoice.setSubtotal(subtotal);
        invoice.setTotalAmount(total);
        invoice.setTaxAmount(total.subtract(subtotal));
    }
}
