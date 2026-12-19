package com.zeelshah.cloudmemory.exception;

/** No free block is large enough for the request. */
public class InsufficientMemoryException extends RuntimeException {

    public InsufficientMemoryException(String message) {
        super(message);
    }
}
