package com.fleetsync.websocket;

import java.util.Map;
import java.util.Optional;

/**
 * Destinos STOMP permitidos y el permiso que exige cada suscripción
 * (CLAUDE.md §8.2). Cualquier otro destino se rechaza.
 */
public final class RealtimeDestinations {

    public static final String FLEET_POSITIONS = "/topic/fleet.positions";
    public static final String FLEET_STATUS = "/topic/fleet.status";
    public static final String DASHBOARD_KPIS = "/topic/dashboard.kpis";
    /** Destino de usuario: el cliente se suscribe a {@code /user/queue/notifications}. */
    public static final String NOTIFICATIONS = "/queue/notifications";
    public static final String USER_NOTIFICATIONS = "/user" + NOTIFICATIONS;

    /** Permiso requerido por destino; valor vacío = basta con estar autenticado. */
    private static final Map<String, String> SUBSCRIBE_PERMISSIONS = Map.of(
            FLEET_POSITIONS, "tracking.read",
            FLEET_STATUS, "tracking.read",
            DASHBOARD_KPIS, "dashboard.read",
            USER_NOTIFICATIONS, "");

    private RealtimeDestinations() {
    }

    /** Permiso para suscribirse; {@code Optional.empty()} si el destino no está permitido. */
    public static Optional<String> requiredPermission(String destination) {
        return Optional.ofNullable(destination).map(SUBSCRIBE_PERMISSIONS::get);
    }
}
