package com.zeelshah.cloudmemory.exception;

/** Stored data no longer matches its digital signature. */
public class IntegrityVerificationException extends RuntimeException {

    public IntegrityVerificationException(String message) {
        super(message);
    }
}
