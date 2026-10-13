package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

/** 400 con código propio cuando falta un dato que depende del estado del recurso (ej. {@code RETURN_INSPECTION_REQUIRED}). */
public class BadRequestException extends ApiException {

    public BadRequestException(String code, String message) {
        super(HttpStatus.BAD_REQUEST, code, message);
    }
}
