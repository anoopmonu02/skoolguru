package com.smsweb.sms.exceptions;

import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.HashMap;
import java.util.Map;

@ControllerAdvice
public class GlobalExceptionHandler {
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });
        return new ResponseEntity<>(errors, HttpStatus.BAD_REQUEST);
    }

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<String> handleConstraintViolationException(ConstraintViolationException ex) {
        // The raw message names tables/constraints: log it, show a plain message (Dec 2026).
        String ref = SafeErrorMessages.newRef();
        log.warn("SAFE-ERROR ref={} constraint violation: {}", ref, ex.getMessage());
        return new ResponseEntity<>("These details could not be saved because they clash with existing data. "
                + "Please check the values and try again. Reference: " + ref + ".", HttpStatus.CONFLICT);
    }

    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleAllExceptions(Exception ex) {
        if (ex instanceof org.springframework.security.access.AccessDeniedException) {
            return new ResponseEntity<>("Access denied.", HttpStatus.FORBIDDEN);
        }
        if (ex instanceof org.springframework.web.server.ResponseStatusException rse) {
            return new ResponseEntity<>(rse.getReason() != null ? SafeErrorMessages.clean(rse.getReason(), "exception") : "",
                    rse.getStatusCode());
        }
        // Unexpected error: full details only in the log, a plain message with a reference for the user.
        String ref = SafeErrorMessages.newRef();
        log.error("SAFE-ERROR ref={} unhandled {}", ref, ex.getClass().getName(), ex);
        return new ResponseEntity<>(SafeErrorMessages.userMessage(ref), HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
