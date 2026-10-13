package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

public class RateLimitExceededException extends ApiException implements RetryAfter {
    public static final String CODE = "RATE_LIMIT_EXCEEDED";

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, CODE, "Demasiadas solicitudes. Inténtalo de nuevo en unos segundos.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    @Override
    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
