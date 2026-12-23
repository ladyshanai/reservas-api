package com.reservas.api.common.exception;

import java.sql.SQLException;
import java.time.DateTimeException;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into a controlled response with a Spanish message and no internal details.
 * Spring Security also delegates its 401/403 here, so the format is the same everywhere.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final String INVALID_DATA = "Hay datos inválidos en el pedido.";
    /** SQLSTATE class 22 (data exception) and code 23505 (unique violation), standard in PostgreSQL. */
    private static final String INVALID_VALUE_CLASS = "22";
    private static final String UNIQUE_VIOLATION = "23505";

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex) {
        log.warn("Error de negocio ({}): {}", ex.getStatus().value(), ex.getMessage());
        ProblemDetail problem = ErrorResponses.of(ex.getStatus(), ex.getMessage());
        ex.getDetails().forEach(problem::setProperty);
        return respond(problem);
    }

    /** Two requests changed the same row at once (e.g. a payment confirmed while it expired). */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handleConcurrentChange(OptimisticLockingFailureException ex) {
        log.warn("Cambio concurrente: {}", ex.getMessage());
        return respond(ErrorResponses.of(HttpStatus.CONFLICT,
                "La reserva cambió mientras la procesábamos. Probá de nuevo."));
    }

    /**
     * The database rejected the data. Two cases are the request's fault: a value it cannot store (an impossible
     * date, a null character) and a row that another request created at the same time. The rest are bugs.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> handleRejectedByDatabase(DataIntegrityViolationException ex) {
        String sqlState = ex.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : null;
        if (sqlState != null && sqlState.startsWith(INVALID_VALUE_CLASS)) {
            log.warn("Valor que la base no acepta (SQLSTATE {})", sqlState);
            return respond(ErrorResponses.of(HttpStatus.BAD_REQUEST, INVALID_DATA));
        }
        if (UNIQUE_VIOLATION.equals(sqlState)) {
            log.warn("Pedido repetido al mismo tiempo (SQLSTATE {})", sqlState);
            return respond(ErrorResponses.of(HttpStatus.CONFLICT,
                    "Ya estábamos procesando ese pedido. Actualizá la página antes de probar de nuevo."));
        }
        return handleUnexpected(ex);
    }

    /** A date so far away that the calendar cannot add days to it. Logged whole, in case it is a bug. */
    @ExceptionHandler(DateTimeException.class)
    ResponseEntity<ProblemDetail> handleImpossibleDate(DateTimeException ex) {
        log.warn("Fecha fuera del calendario", ex);
        return respond(ErrorResponses.of(HttpStatus.BAD_REQUEST, INVALID_DATA));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        return respond(ErrorResponses.of(HttpStatus.UNAUTHORIZED));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        log.warn("Acceso denegado: {}", ex.getMessage());
        return respond(ErrorResponses.of(HttpStatus.FORBIDDEN));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        log.error("Error inesperado", ex);
        return respond(ErrorResponses.of(HttpStatus.INTERNAL_SERVER_ERROR));
    }

    /** Bean Validation errors: one Spanish message per invalid field. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        ProblemDetail problem = ErrorResponses.of(HttpStatus.BAD_REQUEST, INVALID_DATA);
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    /** Standard Spring MVC errors (404, 405, 415, unreadable body...): same format, Spanish message. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body,
            HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ProblemDetail problem = ErrorResponses.of(statusCode);
        return ResponseEntity.status(statusCode).headers(headers).body(problem);
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
