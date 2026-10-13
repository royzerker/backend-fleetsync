package com.fleetsync.security;

import static com.fleetsync.entity.enums.RoleCode.CLIENTE;
import static com.fleetsync.entity.enums.RoleCode.FINANZAS;
import static com.fleetsync.entity.enums.RoleCode.OPERADOR;

import java.util.EnumSet;
import java.util.Set;

import com.fleetsync.entity.enums.RoleCode;

/**
 * Catálogo de permisos {@code <recurso>.<acción>} y su asignación por defecto a
 * roles. Fuente: {@code docs/prd/README.md} §4 (catálogo) y §5 (matriz).
 * <p>
 * ADMINISTRADOR recibe siempre todos los permisos, por eso no figura en
 * {@code defaultRoles}. Al agregar un permiso: añadirlo aquí y en el README.
 */
public enum PermissionCatalog {

    // Seguridad
    USER_READ("user.read", "Ver usuarios", Module.SEGURIDAD, "Listar y ver usuarios internos"),
    USER_CREATE("user.create", "Crear usuarios", Module.SEGURIDAD, "Crear usuarios internos"),
    USER_UPDATE("user.update", "Editar usuarios", Module.SEGURIDAD, "Editar usuarios, cambiar rol, restablecer contraseña"),
    USER_DEACTIVATE("user.deactivate", "Activar/desactivar usuarios", Module.SEGURIDAD, "Activar o desactivar usuarios"),
    ROLE_READ("role.read", "Ver roles", Module.SEGURIDAD, "Ver roles y sus permisos"),
    ROLE_UPDATE("role.update", "Editar permisos de roles", Module.SEGURIDAD, "Asignar o quitar permisos a un rol"),
    AUDIT_READ("audit.read", "Ver auditoría", Module.SEGURIDAD, "Consultar la bitácora de auditoría"),

    // Clientes
    CLIENT_READ("client.read", "Ver clientes", Module.CLIENTES, "Listar y ver clientes", OPERADOR, FINANZAS),
    CLIENT_CREATE("client.create", "Registrar clientes", Module.CLIENTES, "Registrar clientes (atención presencial)", OPERADOR),
    CLIENT_UPDATE("client.update", "Editar clientes", Module.CLIENTES, "Editar datos de clientes", OPERADOR),
    CLIENT_BLOCK("client.block", "Bloquear clientes", Module.CLIENTES, "Bloquear, desbloquear o inactivar clientes", OPERADOR),

    // Flota
    VEHICLE_CATALOG_READ("vehicle_catalog.read", "Ver catálogos de flota", Module.FLOTA, "Ver marcas, modelos y categorías", OPERADOR, FINANZAS),
    VEHICLE_CATALOG_MANAGE("vehicle_catalog.manage", "Gestionar catálogos de flota", Module.FLOTA, "Crear y editar marcas, modelos y categorías"),
    VEHICLE_READ("vehicle.read", "Ver vehículos", Module.FLOTA, "Listar y ver vehículos (vista interna)", OPERADOR, FINANZAS),
    VEHICLE_CREATE("vehicle.create", "Registrar vehículos", Module.FLOTA, "Registrar vehículos"),
    VEHICLE_UPDATE("vehicle.update", "Editar vehículos", Module.FLOTA, "Editar datos y fotos de vehículos", OPERADOR),
    VEHICLE_DELETE("vehicle.delete", "Dar de baja vehículos", Module.FLOTA, "Baja lógica de un vehículo"),
    VEHICLE_CHANGE_STATUS("vehicle.change_status", "Cambiar estado de vehículos", Module.FLOTA, "Cambiar el estado operativo manualmente", OPERADOR),
    RENTAL_BROWSE("rental.browse", "Ver catálogo de alquiler", Module.FLOTA, "Ver vehículos disponibles para alquilar", OPERADOR, CLIENTE),

    // Monitoreo
    TRACKING_READ("tracking.read", "Ver monitoreo", Module.MONITOREO, "Ver mapa, posiciones y recorridos", OPERADOR),

    // Mantenimiento
    MAINTENANCE_READ("maintenance.read", "Ver mantenimientos", Module.MANTENIMIENTO, "Ver mantenimientos", OPERADOR),
    MAINTENANCE_CREATE("maintenance.create", "Programar mantenimientos", Module.MANTENIMIENTO, "Programar mantenimientos", OPERADOR),
    MAINTENANCE_UPDATE("maintenance.update", "Gestionar mantenimientos", Module.MANTENIMIENTO, "Editar, iniciar, completar o cancelar mantenimientos", OPERADOR),

    // Contratos
    CONTRACT_READ("contract.read", "Ver contratos", Module.CONTRATOS, "Ver contratos (CLIENTE: solo los suyos)", OPERADOR, FINANZAS, CLIENTE),
    CONTRACT_REQUEST("contract.request", "Solicitar alquiler", Module.CONTRATOS, "Solicitar un alquiler y cancelar la propia solicitud pendiente", CLIENTE),
    CONTRACT_CREATE("contract.create", "Crear contratos", Module.CONTRATOS, "Crear contratos para cualquier cliente", OPERADOR),
    CONTRACT_UPDATE("contract.update", "Editar contratos", Module.CONTRATOS, "Editar notas y condiciones de contratos pendientes", OPERADOR),
    CONTRACT_APPROVE("contract.approve", "Aprobar solicitudes", Module.CONTRATOS, "Aprobar o rechazar solicitudes pendientes", OPERADOR),
    CONTRACT_DELIVER("contract.deliver", "Entregar vehículos", Module.CONTRATOS, "Registrar acta de entrega", OPERADOR),
    CONTRACT_RETURN("contract.return", "Recibir vehículos", Module.CONTRATOS, "Registrar acta de devolución", OPERADOR),
    CONTRACT_CANCEL("contract.cancel", "Cancelar contratos", Module.CONTRATOS, "Cancelar contratos", OPERADOR),

    // SLA
    SLA_READ("sla.read", "Ver SLA", Module.SLA, "Ver SLA y mediciones", OPERADOR, FINANZAS),
    SLA_MANAGE("sla.manage", "Gestionar SLA", Module.SLA, "Definir SLA y registrar mediciones manuales", OPERADOR),

    // Facturación
    INVOICE_READ("invoice.read", "Ver facturas", Module.FACTURACION, "Ver facturas (CLIENTE: solo las suyas)", OPERADOR, FINANZAS, CLIENTE),
    INVOICE_CREATE("invoice.create", "Emitir facturas manuales", Module.FACTURACION, "Emitir facturas de cargos adicionales", FINANZAS),
    INVOICE_VOID("invoice.void", "Anular facturas", Module.FACTURACION, "Anular facturas sin pagos", FINANZAS),
    PAYMENT_READ("payment.read", "Ver pagos", Module.FACTURACION, "Ver pagos (CLIENTE: solo los suyos)", OPERADOR, FINANZAS, CLIENTE),
    PAYMENT_CREATE("payment.create", "Registrar pagos", Module.FACTURACION, "Registrar pagos", FINANZAS),
    PAYMENT_VOID("payment.void", "Anular pagos", Module.FACTURACION, "Anular pagos", FINANZAS),

    // Alertas
    ALERT_READ("alert.read", "Ver alertas", Module.ALERTAS, "Ver alertas operativas", OPERADOR, FINANZAS),
    ALERT_MANAGE("alert.manage", "Gestionar alertas", Module.ALERTAS, "Resolver o descartar alertas", OPERADOR, FINANZAS),

    // Reportes
    DASHBOARD_READ("dashboard.read", "Ver dashboard", Module.REPORTES, "Ver dashboard de KPIs", OPERADOR, FINANZAS),
    REPORT_READ("report.read", "Ver reportes", Module.REPORTES, "Ver reportes de ocupación, ingresos y morosidad", OPERADOR, FINANZAS),
    REPORT_EXPORT("report.export", "Exportar reportes", Module.REPORTES, "Exportar reportes a CSV", FINANZAS);

    /** Módulo funcional al que pertenece el permiso (columna {@code permission.module}). */
    public enum Module {
        SEGURIDAD, CLIENTES, FLOTA, MONITOREO, MANTENIMIENTO, CONTRATOS, SLA, FACTURACION, ALERTAS, REPORTES
    }

    private final String code;
    private final String displayName;
    private final Module module;
    private final String description;
    private final Set<RoleCode> defaultRoles;

    PermissionCatalog(String code, String displayName, Module module, String description, RoleCode... defaultRoles) {
        this.code = code;
        this.displayName = displayName;
        this.module = module;
        this.description = description;
        this.defaultRoles = defaultRoles.length == 0 ? EnumSet.noneOf(RoleCode.class) : EnumSet.of(defaultRoles[0], defaultRoles);
    }

    public String code() {
        return code;
    }

    public String displayName() {
        return displayName;
    }

    public Module module() {
        return module;
    }

    public String description() {
        return description;
    }

    /** ¿El rol recibe este permiso por defecto? ADMINISTRADOR siempre. */
    public boolean isDefaultFor(RoleCode role) {
        return role == RoleCode.ADMINISTRADOR || defaultRoles.contains(role);
    }
}
