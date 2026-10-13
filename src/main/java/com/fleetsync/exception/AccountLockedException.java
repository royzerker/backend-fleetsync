package com.fleetsync.exception;

import org.springframework.http.HttpStatus;

/** 423: cuenta bloqueada temporalmente por intentos fallidos de login (RN-01-08). */
public class AccountLockedException extends ApiException implements RetryAfter {

    public static final String CODE = "ACCOUNT_TEMPORARILY_LOCKED";

    private final long retryAfterSeconds;

    public AccountLockedException(long retryAfterSeconds) {
        super(HttpStatus.LOCKED, CODE, "Demasiados intentos fallidos. Inténtalo de nuevo en "
                + Math.max(1, (retryAfterSeconds + 59) / 60) + " minuto(s).");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    @Override
    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
