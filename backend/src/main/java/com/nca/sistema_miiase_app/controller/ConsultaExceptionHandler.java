package com.nca.sistema_miiase_app.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Public queries (map and occurrences): answers invalid filters here. Without it the error goes to /error,
 * which the security chain denies, and the client gets 401 instead of 400.
 */
@RestControllerAdvice(assignableTypes = {MapController.class, OccurrenceController.class})
public class ConsultaExceptionHandler {
    public record ErrorDto(String message) { }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorDto> status(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(new ErrorDto(exception.getReason()));
    }

    /** A filter that does not bind (e.g. categoriaHospedeiro or anoInicial with an unknown value). */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ErrorDto> invalid(BindException exception) {
        String fields = String.join(", ", exception.getFieldErrors().stream().map(error -> error.getField()).distinct().toList());
        return ResponseEntity.badRequest().body(new ErrorDto("Filtro invalido: " + (fields.isEmpty() ? "confira os parametros" : fields)));
    }
}
