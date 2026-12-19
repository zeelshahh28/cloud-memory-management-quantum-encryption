package com.zeelshah.cloudmemory.exception;

/** The memory node is offline. */
public class NodeUnavailableException extends RuntimeException {

    public NodeUnavailableException(String message) {
        super(message);
    }
}
