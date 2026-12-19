package com.zeelshah.cloudmemory.dto;

import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import com.zeelshah.cloudmemory.memory.MemoryBlock;
import com.zeelshah.cloudmemory.memory.MemoryStatus;

import java.util.List;

/** Outcome of the built-in fragmentation experiment for one allocation strategy. */
public record StrategyDemoResult(
        AllocationStrategy strategy,
        int smallRequestPlacedAt,
        List<MemoryBlock> finalLayout,
        MemoryStatus statusAfterSmallRequest,
        boolean largeRequestFits) {
}
