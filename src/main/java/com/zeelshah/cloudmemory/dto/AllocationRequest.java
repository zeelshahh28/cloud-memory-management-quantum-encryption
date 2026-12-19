package com.zeelshah.cloudmemory.dto;

import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The strategy is optional; First Fit is used when it is left out. */
public record AllocationRequest(
        @NotNull @Min(1) Integer sizeKb,
        AllocationStrategy strategy,
        @Size(max = 100) String label) {
}
