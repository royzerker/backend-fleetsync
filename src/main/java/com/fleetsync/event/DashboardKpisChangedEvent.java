package com.fleetsync.event;

import java.time.Instant;

/**
 * Cambió un dato que alimenta los KPIs (pago, factura, contrato). Tras el commit se
 * avisa en {@code /topic/dashboard.kpis} para que el dashboard se recargue (PRD-10).
 */
public record DashboardKpisChangedEvent(String reason, Instant occurredAt) {
}
