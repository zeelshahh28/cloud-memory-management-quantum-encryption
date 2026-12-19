package com.zeelshah.cloudmemory.dto;

import com.zeelshah.cloudmemory.model.SecurityLogEntry;
import com.zeelshah.cloudmemory.model.SecurityOperation;

import java.time.Instant;

public record SecurityLogResponse(
        Instant timestamp, String username, SecurityOperation operation, boolean success, String details) {

    public static SecurityLogResponse from(SecurityLogEntry entry) {
        return new SecurityLogResponse(entry.getTimestamp(), entry.getUsername(),
                entry.getOperation(), entry.isSuccess(), entry.getDetails());
    }
}
