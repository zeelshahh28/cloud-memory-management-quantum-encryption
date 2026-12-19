package com.zeelshah.cloudmemory.memory;

/**
 * Snapshot of one memory region.
 *
 * @param externalFragmentationPercent how much of the free memory is unusable for a single large request:
 *                                     0 means all free memory is one block, values near 100 mean it is scattered
 */
public record MemoryStatus(
        int totalKb,
        int usedKb,
        int freeKb,
        double utilizationPercent,
        int largestFreeBlockKb,
        int freeBlockCount,
        double externalFragmentationPercent) {
}
