package com.fleetsync.exception;

import java.net.URI;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Construcción uniforme de {@link ProblemDetail} (RFC 7807) para toda la API:
 * el manejador global, el entry point de seguridad y el access denied handler.
 */
public final class ProblemDetails {

    public static final String CODE_PROPERTY = "code";
    public static final String ERRORS_PROPERTY = "errors";

    private static final String TYPE_BASE = "https://fleetsync.app/problems/";

    private ProblemDetails() {
    }

    public static ProblemDetail of(HttpStatusCode status, String code, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create(TYPE_BASE + code.toLowerCase().replace('_', '-')));
        problem.setProperty(CODE_PROPERTY, code);
        return problem;
    }
}
