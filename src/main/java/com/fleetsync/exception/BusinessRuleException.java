package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

/**
 * 422: la petición es válida pero viola una regla de negocio
 * (ej. {@code CLIENT_DELINQUENT}, {@code INVALID_STATUS_TRANSITION}).
 */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }
}
