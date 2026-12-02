package com.kadha.store.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Helper for responses that should be sent with HTTP 201 Created. */
public final class ResponseEntity201 {
    private ResponseEntity201() {}

    public static ResponseEntity<Object> created(Object body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }
}
