package com.fleetsync.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Propiedades de la aplicación (prefijo {@code fleetsync}). Cada valor proviene
 * de una variable de entorno declarada en {@code .env.example}.
 */
@Validated
@ConfigurationProperties(prefix = "fleetsync")
public record FleetsyncProperties(
        @NotNull @DefaultValue("America/Lima") ZoneId timezone,
        @Valid @NotNull @DefaultValue Jwt jwt,
        @Valid @NotNull @DefaultValue Cors cors,
        @Valid @NotNull @DefaultValue RateLimit rateLimit,
        @Valid @NotNull @DefaultValue Login login,
        @Valid @NotNull @DefaultValue Tracking tracking,
        @Valid @NotNull @DefaultValue Alerts alerts,
        @Valid @NotNull @DefaultValue Billing billing,
        @Valid @NotNull @DefaultValue Upload upload,
        @Valid @NotNull @DefaultValue Seed seed,
        @NotNull @DefaultValue("http://localhost:4200") String frontendUrl,
        @NotNull @DefaultValue("30m") Duration passwordResetTokenTtl,
        @Valid @NotNull @DefaultValue Jobs jobs) {

    public record Jwt(
            String secret,
            @DefaultValue("15m") Duration accessTokenExpiration,
            @DefaultValue("7d") Duration refreshTokenExpiration) {
    }

    public record Cors(@DefaultValue("http://localhost:4200") List<String> allowedOrigins) {
    }

    public record RateLimit(
            @Positive @DefaultValue("60") int apiPerMinute,
            @Positive @DefaultValue("10") int authPerMinute,
            @Positive @DefaultValue("120") int trackingPerMinute) {
    }

    public record Login(
            @Positive @DefaultValue("5") int maxFailedAttempts,
            @DefaultValue("15m") Duration lockDuration) {
    }

    public record Tracking(
            String deviceApiKey,
            @DefaultValue("false") boolean simulatorEnabled,
            @DefaultValue("5s") Duration simulatorInterval,
            @Positive @DefaultValue("90") int telemetryRetentionDays) {
    }

    public record Alerts(
            @Positive @DefaultValue("3") int contractExpiryDays,
            @Positive @DefaultValue("3") int invoiceDueDays,
            @Positive @DefaultValue("3") int maintenanceDays,
            @Positive @DefaultValue("15") int documentExpiryDays) {
    }

    public record Billing(
            @DecimalMin("0.00") @DecimalMax("1.00") @DefaultValue("0.18") BigDecimal igvRate,
            @Positive @DefaultValue("7") int invoiceDueDays) {
    }

    public record Upload(@DefaultValue("./uploads") String dir) {
    }

    /**
     * Expresiones cron de los jobs (se evalúan en la zona {@code fleetsync.timezone}).
     * {@code manualTriggerEnabled} habilita {@code POST /admin/jobs/{nombre}/run} (solo dev y pruebas).
     */
    public record Jobs(
            @DefaultValue("0 30 3 * * *") String tokenCleanupCron,
            @DefaultValue("0 0 3 * * *") String telemetryPurgeCron,
            @DefaultValue("0 10 0 * * *") String contractLifecycleCron,
            @DefaultValue("0 20 0 * * *") String periodicInvoiceCron,
            @DefaultValue("0 30 0 * * *") String invoiceOverdueCron,
            @DefaultValue("0 0 7 * * *") String maintenanceReminderCron,
            @DefaultValue("0 10 7 * * *") String documentExpiryCron,
            @DefaultValue("0 0 1 * * *") String slaMeasurementCron,
            @DefaultValue("0 30 1 * * *") String kpiSnapshotCron,
            @DefaultValue("false") boolean manualTriggerEnabled) {
    }

    public record Seed(
            @DefaultValue("false") boolean demoData,
            String defaultPassword,
            String adminEmail,
            String adminPassword) {
    }
}
