package com.fleetsync.service;

import java.util.UUID;

import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.VehicleStatus;

public interface VehicleStatusService {
    void changeStatus(Vehicle vehicle, VehicleStatus newStatus, String reason, UUID actorUserId);

    void recordInitialStatus(Vehicle vehicle, UUID actorUserId);
}
