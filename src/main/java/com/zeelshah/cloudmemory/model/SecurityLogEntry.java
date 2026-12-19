package com.zeelshah.cloudmemory.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "security_log")
public class SecurityLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant timestamp;

    /** Kept as text, not as a relation, because failed logins may name users that do not exist. */
    @Column(length = 64)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SecurityOperation operation;

    @Column(nullable = false)
    private boolean success;

    @Column(length = 500)
    private String details;

    protected SecurityLogEntry() {
        // required by JPA
    }

    public SecurityLogEntry(String username, SecurityOperation operation, boolean success, String details) {
        this.timestamp = Instant.now();
        this.username = username;
        this.operation = operation;
        this.success = success;
        this.details = details;
    }

    public Long getId() {
        return id;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getUsername() {
        return username;
    }

    public SecurityOperation getOperation() {
        return operation;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getDetails() {
        return details;
    }
}
