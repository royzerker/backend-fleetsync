package com.fleetsync.repository.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.VehicleStatus;

public final class KpiProjections {
    private KpiProjections() {
    }

    public record StatusCount(VehicleStatus status, long count) {
    }

    public record CategoryOccupancy(String category, long total, long rented) {
    }

    public record DailyAmount(LocalDate date, BigDecimal amount) {
    }

    public record MethodAmount(PaymentMethod method, BigDecimal amount) {
    }

    public record CategoryAmount(String category, BigDecimal amount) {
    }
}
