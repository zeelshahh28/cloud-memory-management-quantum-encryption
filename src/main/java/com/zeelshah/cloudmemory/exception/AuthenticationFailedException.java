package com.zeelshah.cloudmemory.exception;

/** The credentials or the token are missing, wrong or expired. */
public class AuthenticationFailedException extends RuntimeException {

    public AuthenticationFailedException(String message) {
        super(message);
    }
}
