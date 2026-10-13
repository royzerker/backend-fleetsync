package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

/** 503: una dependencia necesaria (ej. Redis para la denylist de JWT) no está disponible. */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String code, String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, code, message);
    }
}
