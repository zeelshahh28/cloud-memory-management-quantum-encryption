package com.zeelshah.cloudmemory.exception;

/** The user is signed in but is not allowed to perform this operation. */
public class UnauthorizedAccessException extends RuntimeException {

    public UnauthorizedAccessException(String message) {
        super(message);
    }
}
