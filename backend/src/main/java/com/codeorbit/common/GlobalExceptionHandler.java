package com.codeorbit.common;

import java.time.Instant;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class);
    public record ErrorBody(Instant timestamp, int status, String message) {}
    private ResponseEntity<ErrorBody> error(int status, String message) {
        return ResponseEntity.status(status).body(new ErrorBody(Instant.now(), status, message));
    }

    @ExceptionHandler(com.codeorbit.security.RateLimitExceeded.class)
    ResponseEntity<ErrorBody> rateLimited(com.codeorbit.security.RateLimitExceeded e) {
        return ResponseEntity.status(429).header("Retry-After", Long.toString(e.retryAfter()))
                .body(new ErrorBody(Instant.now(), 429, "Too many requests. Try again later."));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> invalid(MethodArgumentNotValidException e) {
        String fields = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage()).collect(Collectors.joining("; "));
        return error(400, fields);
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ErrorBody> status(ResponseStatusException e) {
        String message = e.getReason();
        return error(e.getStatusCode().value(), message == null || message.isBlank() ? "Unable to complete this request" : message);
    }
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorBody> tooLarge() { return error(413, "Avatar must be at most 2 MB"); }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorBody> conflict(DataIntegrityViolationException e) {
        Throwable cause = e;
        while (cause != null) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException constraint) {
                String name = constraint.getConstraintName();
                if (name != null && (name.equalsIgnoreCase("users_username_lower_unique") || name.equalsIgnoreCase("users_username_key") || name.equalsIgnoreCase("users_email_key")))
                    return error(409, "Username or email is already in use");
            }
            cause = cause.getCause();
        }
        log.warn("Database integrity constraint prevented a request");
        return error(500, "Unable to complete this request");
    }
    @ExceptionHandler(org.springframework.web.client.RestClientException.class)
    ResponseEntity<ErrorBody> upstream() { return error(502, "An external service could not complete the request. Please try again later."); }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorBody> unreadable() { return error(400, "Invalid request body"); }
    @ExceptionHandler(org.springframework.web.ErrorResponseException.class)
    ResponseEntity<ErrorBody> web(org.springframework.web.ErrorResponseException e) {
        return error(e.getStatusCode().value(), e.getBody().getDetail());
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unexpected(Exception e) {
        if (e instanceof org.springframework.web.ErrorResponse web) {
            return error(web.getStatusCode().value(), web.getBody().getDetail());
        }
        log.error("Unexpected request failure", e);
        return error(500, "Unable to complete this request");
    }
}
