package com.kadha.store.service;

import org.springframework.http.HttpStatus;

// An error the API returns to the browser as { "error": "..." } with this HTTP status.
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
