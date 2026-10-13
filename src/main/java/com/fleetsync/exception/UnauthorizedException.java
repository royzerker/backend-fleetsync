package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

/** 401: credenciales o tokens inválidos. Los mensajes son genéricos (CLAUDE.md §6.7). */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String code, String message) {
        super(HttpStatus.UNAUTHORIZED, code, message);
    }
}
