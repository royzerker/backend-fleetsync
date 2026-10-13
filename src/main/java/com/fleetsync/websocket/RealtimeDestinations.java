package com.fleetsync.websocket;

import java.util.Map;
import java.util.Optional;

public final class RealtimeDestinations {
    public static final String FLEET_POSITIONS = "/topic/fleet.positions";
    public static final String FLEET_STATUS = "/topic/fleet.status";
    public static final String DASHBOARD_KPIS = "/topic/dashboard.kpis";

    public static final String NOTIFICATIONS = "/queue/notifications";
    public static final String USER_NOTIFICATIONS = "/user" + NOTIFICATIONS;

    private static final Map<String, String> SUBSCRIBE_PERMISSIONS = Map.of(
            FLEET_POSITIONS, "tracking.read",
            FLEET_STATUS, "tracking.read",
            DASHBOARD_KPIS, "dashboard.read",
            USER_NOTIFICATIONS, "");

    private RealtimeDestinations() {
    }

    public static Optional<String> requiredPermission(String destination) {
        return Optional.ofNullable(destination).map(SUBSCRIBE_PERMISSIONS::get);
    }
}
