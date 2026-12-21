package com.krikbuzz.exception;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiErrors {

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<?> status(ResponseStatusException ex) {
    var response = ResponseEntity.status(ex.getStatusCode());
    if (ex.getStatusCode().value() == 429) response.header("Retry-After", "10");
    return response.body(
      Map.of(
        "error",
        ex.getReason() == null ? "Request failed" : ex.getReason()
      )
    );
  }

  @ExceptionHandler({
    MethodArgumentNotValidException.class,
    IllegalArgumentException.class,
    org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
    org.springframework.http.converter.HttpMessageNotReadableException.class,
  })
  ResponseEntity<?> validation(Exception ex) {
    return ResponseEntity.badRequest().body(
      Map.of("error", "Invalid request fields")
    );
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<?> conflict() {
    return ResponseEntity.status(409).body(
      Map.of("error", "Record already exists or conflicts with current state")
    );
  }

  @ExceptionHandler(
    org.springframework.dao.DataAccessResourceFailureException.class
  )
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(
      Map.of("error", "Persistent storage temporarily unavailable")
    );
  }

  @ExceptionHandler(
    org.springframework.web.servlet.resource.NoResourceFoundException.class
  )
  ResponseEntity<?> notFound() {
    return ResponseEntity.status(404).body(
      Map.of("error", "Resource not found")
    );
  }

  @ExceptionHandler(
    org.springframework.web.HttpRequestMethodNotSupportedException.class
  )
  ResponseEntity<?> methodNotAllowed() {
    return ResponseEntity.status(405).body(
      Map.of("error", "Method not allowed")
    );
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<?> unexpected(Exception error) {
    org.slf4j.LoggerFactory.getLogger(ApiErrors.class).error(
      "Request failed ({})",
      error.getClass().getSimpleName()
    );
    return ResponseEntity.status(500).body(
      Map.of("error", "Internal server error")
    );
  }
}
