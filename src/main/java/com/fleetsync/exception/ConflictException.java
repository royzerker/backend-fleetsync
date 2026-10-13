package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

/**
 * 409: conflicto de unicidad, de estado o de concurrencia
 * (ej. {@code PLATE_ALREADY_EXISTS}, {@code VEHICLE_NOT_AVAILABLE}).
 */
public class ConflictException extends ApiException {

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
