package com.zeelshah.cloudmemory.dto;

import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import com.zeelshah.cloudmemory.model.AllocationStatus;
import com.zeelshah.cloudmemory.model.MemoryAllocation;

import java.time.Instant;

/** What the API shows about an allocation. Key material and ciphertext are never part of it. */
public record AllocationResponse(
        Long id,
        String owner,
        String node,
        int startAddress,
        int sizeKb,
        AllocationStrategy strategy,
        String label,
        AllocationStatus status,
        boolean hasData,
        Instant createdAt,
        Instant freedAt) {

    public static AllocationResponse from(MemoryAllocation allocation) {
        return new AllocationResponse(
                allocation.getId(),
                allocation.getOwner().getUsername(),
                allocation.getNodeName(),
                allocation.getStartAddress(),
                allocation.getSizeKb(),
                allocation.getStrategy(),
                allocation.getLabel(),
                allocation.getStatus(),
                allocation.getStoredData() != null,
                allocation.getCreatedAt(),
                allocation.getFreedAt());
    }
}
