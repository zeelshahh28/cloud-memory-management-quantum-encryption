package com.zeelshah.cloudmemory.model;

import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/** One block of memory that a user holds on a node. The row stays after the block is freed, as history. */
@Entity
@Table(name = "memory_allocations")
public class MemoryAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "owner_id")
    private UserAccount owner;

    @Column(nullable = false, length = 50)
    private String nodeName;

    @Column(nullable = false)
    private int startAddress;

    @Column(nullable = false)
    private int sizeKb;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AllocationStrategy strategy;

    @Column(length = 100)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AllocationStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant freedAt;

    @Embedded
    private KeyMaterial keys;

    @Embedded
    private StoredData storedData;

    protected MemoryAllocation() {
        // required by JPA
    }

    public MemoryAllocation(UserAccount owner, String nodeName, int startAddress, int sizeKb,
                            AllocationStrategy strategy, String label, KeyMaterial keys) {
        this.owner = owner;
        this.nodeName = nodeName;
        this.startAddress = startAddress;
        this.sizeKb = sizeKb;
        this.strategy = strategy;
        this.label = label;
        this.keys = keys;
        this.status = AllocationStatus.ALLOCATED;
        this.createdAt = Instant.now();
    }

    /** Marks the block as freed and erases its keys and data, so nothing readable is left behind. */
    public void release() {
        this.status = AllocationStatus.FREED;
        this.freedAt = Instant.now();
        this.keys = null;
        this.storedData = null;
    }

    public boolean isActive() {
        return status == AllocationStatus.ALLOCATED;
    }

    public Long getId() {
        return id;
    }

    public UserAccount getOwner() {
        return owner;
    }

    public String getNodeName() {
        return nodeName;
    }

    public int getStartAddress() {
        return startAddress;
    }

    public int getSizeKb() {
        return sizeKb;
    }

    public AllocationStrategy getStrategy() {
        return strategy;
    }

    public String getLabel() {
        return label;
    }

    public AllocationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getFreedAt() {
        return freedAt;
    }

    public KeyMaterial getKeys() {
        return keys;
    }

    public StoredData getStoredData() {
        return storedData;
    }

    public void setStoredData(StoredData storedData) {
        this.storedData = storedData;
    }
}
