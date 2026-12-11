package com.reservas.api.common.exception;

import java.time.Instant;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Single place where error bodies are built (RFC 9457), with Spanish titles
 * and a timestamp. Every error of the API goes through here.
 */
public final class ErrorResponses {

    private static final Map<Integer, String> TITLES = Map.ofEntries(
            Map.entry(400, "Pedido inválido"),
            Map.entry(401, "No autenticado"),
            Map.entry(403, "Acceso denegado"),
            Map.entry(404, "No encontrado"),
            Map.entry(405, "Método no permitido"),
            Map.entry(409, "Conflicto"),
            Map.entry(413, "Archivo demasiado grande"),
            Map.entry(415, "Tipo de contenido no soportado"),
            Map.entry(422, "Regla de negocio no cumplida"),
            Map.entry(429, "Demasiados intentos"),
            Map.entry(500, "Error interno"));

    private static final Map<Integer, String> DEFAULT_DETAILS = Map.of(
            400, "El pedido no es válido.",
            401, "Iniciá sesión para continuar.",
            403, "No tenés permiso para esta acción.",
            404, "El recurso solicitado no existe.",
            405, "El método HTTP no está permitido para este recurso.",
            413, "El archivo supera el tamaño máximo permitido (5 MB).",
            415, "El tipo de contenido no está soportado.",
            500, "Ocurrió un error. Intentá de nuevo más tarde.");

    private ErrorResponses() {
    }

    public static ProblemDetail of(HttpStatusCode status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        return decorate(problem);
    }

    /** Error with the default Spanish message of its status. */
    public static ProblemDetail of(HttpStatusCode status) {
        return of(status, defaultDetail(status));
    }

    /** Adds the Spanish title and the timestamp to a body built elsewhere (e.g. by Spring). */
    public static ProblemDetail decorate(ProblemDetail problem) {
        problem.setTitle(TITLES.getOrDefault(problem.getStatus(), HttpStatus.valueOf(problem.getStatus()).name()));
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    public static String defaultDetail(HttpStatusCode status) {
        return DEFAULT_DETAILS.getOrDefault(status.value(), DEFAULT_DETAILS.get(400));
    }
}
