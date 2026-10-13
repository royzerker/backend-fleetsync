package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * Excepción base de negocio. Lleva el estado HTTP y un código estable
 * (ej. {@code VEHICLE_NOT_AVAILABLE}) que el frontend puede interpretar.
 * El mensaje se muestra al usuario final, por eso se escribe en español.
 */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
