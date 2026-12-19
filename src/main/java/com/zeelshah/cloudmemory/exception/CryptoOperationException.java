package com.zeelshah.cloudmemory.exception;

/** A cryptographic operation failed, for example because data was tampered with or a key does not match. */
public class CryptoOperationException extends RuntimeException {

    public CryptoOperationException(String message, Throwable cause) {
        super(message, cause);
    }

    public CryptoOperationException(String message) {
        super(message);
    }
}
