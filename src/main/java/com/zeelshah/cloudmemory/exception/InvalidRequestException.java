package com.zeelshah.cloudmemory.exception;

/** The request is malformed or breaks a rule of the simulation. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
