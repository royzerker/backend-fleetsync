package com.fleetsync.scheduler;

/**
 * Job que puede ejecutarse a mano desde {@code POST /api/v1/admin/jobs/{name}/run}
 * (solo dev y pruebas, PRD-09 §7). La ejecución manual usa el mismo lock Redis
 * que la programada.
 */
public interface ManualJob {

    /** Nombre en kebab-case, igual al del lock ({@code fleetsync:lock:job:<name>}). */
    String name();

    /** Ejecuta el job con su lock; devuelve {@code false} si otra instancia lo tenía. */
    boolean runNow();
}
