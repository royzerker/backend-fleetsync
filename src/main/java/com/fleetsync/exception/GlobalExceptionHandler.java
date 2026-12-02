package com.fleetsync.exception;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";
    public static final String DATA_INTEGRITY_VIOLATION = "DATA_INTEGRITY_VIOLATION";
    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String INVALID_SORT = "INVALID_SORT";
    private static final String INVALID_SORT_DETAIL = "El parámetro sort no es válido: usa propiedad,asc o propiedad,desc.";

    public record FieldViolation(String field, String message) {
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(ApiException ex) {
        ProblemDetail problem = ProblemDetails.of(ex.getStatus(), ex.getCode(), ex.getStatus().getReasonPhrase(),
                ex.getMessage());
        ResponseEntity.BodyBuilder response = ResponseEntity.status(ex.getStatus());
        if (ex instanceof RetryAfter retryAfter) {
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, retryAfter.retryAfterSeconds())));
        }
        return response.body(problem);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<FieldViolation> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldViolation(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return validationProblem(errors);
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ProblemDetail handleInvalidSortProperty(PropertyReferenceException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, INVALID_SORT, "Bad Request", INVALID_SORT_DETAIL);
    }

    // Un sort con una propiedad inexistente llega envuelto así desde Spring Data JPA.
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ProblemDetail handleInvalidDataAccess(InvalidDataAccessApiUsageException ex) {
        String message = ex.getMessage() == null ? "" : ex.getMessage();
        if (message.startsWith("Sort expression") || ex.getCause() instanceof PropertyReferenceException) {
            return ProblemDetails.of(HttpStatus.BAD_REQUEST, INVALID_SORT, "Bad Request", INVALID_SORT_DETAIL);
        }
        log.error("Error no controlado", ex);
        return ProblemDetails.of(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR, "Internal Server Error",
                "Ocurrió un error inesperado. Inténtalo más tarde.");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, CONCURRENT_MODIFICATION, "Conflict",
                "El registro fue modificado por otro usuario. Recarga los datos e inténtalo de nuevo.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Violación de integridad de datos: {}", ex.getMostSpecificCause().getMessage());
        return ProblemDetails.of(HttpStatus.CONFLICT, DATA_INTEGRITY_VIOLATION, "Conflict",
                "La operación entra en conflicto con datos existentes.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return ProblemDetails.of(HttpStatus.FORBIDDEN, ACCESS_DENIED, "Forbidden",
                "No tienes permiso para realizar esta operación.");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex) {
        return ProblemDetails.of(HttpStatus.UNAUTHORIZED, UNAUTHORIZED, "Unauthorized",
                "Debes iniciar sesión para acceder a este recurso.");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Error no controlado", ex);
        return ProblemDetails.of(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR, "Internal Server Error",
                "Ocurrió un error inesperado. Inténtalo más tarde.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toViolation)
                .toList();
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey(ProblemDetails.CODE_PROPERTY))) {
            problem.setProperty(ProblemDetails.CODE_PROPERTY, defaultCode(statusCode));
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private static ProblemDetail validationProblem(List<FieldViolation> errors) {
        ProblemDetail problem = ProblemDetails.of(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, "Bad Request",
                "La solicitud contiene datos inválidos.");
        problem.setProperty(ProblemDetails.ERRORS_PROPERTY, errors);
        return problem;
    }

    private static FieldViolation toViolation(FieldError error) {
        return new FieldViolation(error.getField(), error.getDefaultMessage());
    }

    private static String defaultCode(HttpStatusCode status) {
        Map<Integer, String> codes = Map.of(
                400, "BAD_REQUEST",
                404, ResourceNotFoundException.CODE,
                405, "METHOD_NOT_ALLOWED",
                406, "NOT_ACCEPTABLE",
                413, "PAYLOAD_TOO_LARGE",
                415, "UNSUPPORTED_MEDIA_TYPE");
        return codes.getOrDefault(status.value(), "HTTP_" + status.value());
    }
}
