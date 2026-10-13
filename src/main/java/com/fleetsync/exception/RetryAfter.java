package com.fleetsync.exception;

/** Excepción que indica al cliente cuándo reintentar (cabecera {@code Retry-After}). */
public interface RetryAfter {

    long retryAfterSeconds();
}
