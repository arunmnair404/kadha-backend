package com.kadha.store.web;

// Reads the token from an "Authorization: Bearer <token>" header.
public final class Auth {
    private Auth() {}

    public static String token(String header) {
        if (header == null || !header.startsWith("Bearer ")) return "";
        return header.substring(7).trim();
    }
}
