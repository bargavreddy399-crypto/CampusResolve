package com.campusresolve.security;

/**
 * Thrown by service-layer authorization checks when a user attempts an unauthorized action.
 */
public class AuthorizationException extends RuntimeException {
    public AuthorizationException(String message) {
        super(message);
    }
}
