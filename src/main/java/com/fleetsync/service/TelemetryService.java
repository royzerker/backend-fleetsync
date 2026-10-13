package com.fleetsync.service;

import java.util.List;

import com.fleetsync.dto.request.TelemetryRequests.TelemetryReading;

public interface TelemetryService {
    String DEVICE_NOT_REGISTERED = "DEVICE_NOT_REGISTERED";
    String INVALID_RECORDED_AT = "INVALID_RECORDED_AT";

    boolean ingest(TelemetryReading reading);

    void ingestFromDevice(TelemetryReading reading);

    void ingestBatchFromDevice(List<TelemetryReading> readings);
}
