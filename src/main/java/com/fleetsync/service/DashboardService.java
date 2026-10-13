package com.fleetsync.service;

import com.fleetsync.dto.response.DashboardResponses.DashboardResponse;

/** Dashboard de KPIs del personal (PRD-10 HU-10-01 y HU-10-02). */
public interface DashboardService {

    /** Tarjetas visibles según los permisos del usuario autenticado. */
    DashboardResponse get();

    /** Borra la caché de KPIs; lo llama el listener de tiempo real antes de avisar a los clientes. */
    void invalidate();
}
