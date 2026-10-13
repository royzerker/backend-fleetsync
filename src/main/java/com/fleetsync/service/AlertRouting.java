package com.fleetsync.service;

import static com.fleetsync.entity.enums.RoleCode.ADMINISTRADOR;
import static com.fleetsync.entity.enums.RoleCode.FINANZAS;
import static com.fleetsync.entity.enums.RoleCode.OPERADOR;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.RoleCode;

/**
 * Severidad por defecto (RN-09-01) y destinatarios por tipo de alerta (PRD-09
 * §6.1). Es la única tabla de enrutamiento: al agregar un tipo, agregarlo aquí.
 */
public final class AlertRouting {

    /** Roles del personal que reciben la alerta + si el cliente dueño también la recibe. */
    public record Route(AlertSeverity defaultSeverity, Set<RoleCode> roles, boolean notifyOwner) {
    }

    private static final Map<AlertType, Route> ROUTES = new EnumMap<>(AlertType.class);

    static {
        route(AlertType.CONTRATO_POR_VENCER, AlertSeverity.MEDIA, true, ADMINISTRADOR, OPERADOR);
        route(AlertType.CONTRATO_VENCIDO, AlertSeverity.ALTA, true, ADMINISTRADOR, OPERADOR);
        route(AlertType.MANTENIMIENTO_PROGRAMADO, AlertSeverity.BAJA, false, ADMINISTRADOR, OPERADOR);
        route(AlertType.SLA_INCUMPLIDO, AlertSeverity.ALTA, false, ADMINISTRADOR, OPERADOR, FINANZAS);
        route(AlertType.FACTURA_POR_VENCER, AlertSeverity.BAJA, true, FINANZAS);
        route(AlertType.FACTURA_VENCIDA, AlertSeverity.ALTA, true, ADMINISTRADOR, FINANZAS);
        route(AlertType.DOCUMENTO_VEHICULO_POR_VENCER, AlertSeverity.MEDIA, false, ADMINISTRADOR, OPERADOR);
        route(AlertType.LICENCIA_CLIENTE_POR_VENCER, AlertSeverity.MEDIA, true, OPERADOR);
        route(AlertType.SOLICITUD_NUEVA, AlertSeverity.MEDIA, false, ADMINISTRADOR, OPERADOR);
        route(AlertType.SOLICITUD_APROBADA, AlertSeverity.BAJA, true);
        route(AlertType.SOLICITUD_RECHAZADA, AlertSeverity.MEDIA, true);
        route(AlertType.SOLICITUD_EXPIRADA, AlertSeverity.MEDIA, true, OPERADOR);
    }

    /** Tipos que se resuelven solos cuando el cliente lee su notificación (RN-09-04). */
    public static final Set<AlertType> RESOLVED_ON_CLIENT_READ =
            EnumSet.of(AlertType.SOLICITUD_APROBADA, AlertType.SOLICITUD_RECHAZADA, AlertType.SOLICITUD_EXPIRADA);

    private AlertRouting() {
    }

    public static Route of(AlertType type) {
        return ROUTES.get(type);
    }

    private static void route(AlertType type, AlertSeverity severity, boolean owner, RoleCode... roles) {
        Set<RoleCode> set = roles.length == 0 ? EnumSet.noneOf(RoleCode.class) : EnumSet.of(roles[0], roles);
        ROUTES.put(type, new Route(severity, Set.copyOf(set), owner));
    }
}
