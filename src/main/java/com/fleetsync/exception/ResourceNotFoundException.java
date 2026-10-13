package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

/**
 * 404: el recurso no existe o no pertenece al usuario autenticado
 * (CLAUDE.md §6.5: no revelar la existencia de recursos ajenos).
 */
public class ResourceNotFoundException extends ApiException {

    public static final String CODE = "RESOURCE_NOT_FOUND";

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, CODE, message);
    }

    /** 404 con un código de negocio propio (ej. {@code DEVICE_NOT_REGISTERED}). */
    public ResourceNotFoundException(String code, String message) {
        super(HttpStatus.NOT_FOUND, code, message);
    }

    public static ResourceNotFoundException of(String resource, Object id) {
        return new ResourceNotFoundException(resource + " no encontrado: " + id);
    }
}
