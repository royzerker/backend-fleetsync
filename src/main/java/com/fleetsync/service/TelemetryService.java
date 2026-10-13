package com.fleetsync.service;

import java.util.List;

import com.fleetsync.dto.request.TelemetryRequests.TelemetryReading;

/**
 * Ingesta de telemetría GPS (PRD-04 HU-04-01 y HU-04-02). El endpoint HTTP y el
 * simulador usan el mismo flujo.
 */
public interface TelemetryService {

    String DEVICE_NOT_REGISTERED = "DEVICE_NOT_REGISTERED";
    String INVALID_RECORDED_AT = "INVALID_RECORDED_AT";

    /**
     * Guarda la lectura en el histórico y, si es la más reciente, mueve el vehículo
     * y publica {@code VehiclePositionUpdatedEvent} (se difunde tras el commit).
     *
     * @return {@code true} si la lectura actualizó la última posición
     */
    boolean ingest(TelemetryReading reading);

    /** Igual que {@link #ingest} pero aplica el rate limit por dispositivo (lecturas HTTP). */
    void ingestFromDevice(TelemetryReading reading);

    /** Lote ordenado por {@code recordedAt}; todo o nada (una lectura inválida rechaza el lote). */
    void ingestBatchFromDevice(List<TelemetryReading> readings);
}
