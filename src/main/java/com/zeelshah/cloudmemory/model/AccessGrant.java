package com.zeelshah.cloudmemory.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Lets the owner of a block give another user read and/or write access to it. */
@Entity
@Table(name = "access_grants",
        uniqueConstraints = @UniqueConstraint(columnNames = {"allocation_id", "user_id"}))
public class AccessGrant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "allocation_id")
    private MemoryAllocation allocation;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private UserAccount user;

    @Column(nullable = false)
    private boolean canRead;

    @Column(nullable = false)
    private boolean canWrite;

    protected AccessGrant() {
        // required by JPA
    }

    public AccessGrant(MemoryAllocation allocation, UserAccount user, boolean canRead, boolean canWrite) {
        this.allocation = allocation;
        this.user = user;
        this.canRead = canRead;
        this.canWrite = canWrite;
    }

    public void update(boolean canRead, boolean canWrite) {
        this.canRead = canRead;
        this.canWrite = canWrite;
    }

    public MemoryAllocation getAllocation() {
        return allocation;
    }

    public UserAccount getUser() {
        return user;
    }

    public boolean canRead() {
        return canRead;
    }

    public boolean canWrite() {
        return canWrite;
    }
}
