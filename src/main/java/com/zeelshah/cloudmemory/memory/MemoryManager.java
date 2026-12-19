package com.zeelshah.cloudmemory.memory;

import com.zeelshah.cloudmemory.exception.InsufficientMemoryException;
import com.zeelshah.cloudmemory.exception.InvalidRequestException;

import java.util.ArrayList;
import java.util.List;

/**
 * Simulates how an operating system hands out one contiguous region of memory
 * using variable-size partitions. The region is kept as an ordered list of blocks
 * that always covers the whole address range, with no gaps and no overlaps.
 */
public class MemoryManager {

    private final int totalSizeKb;
    private final List<MemoryBlock> blocks = new ArrayList<>();

    public MemoryManager(int totalSizeKb) {
        if (totalSizeKb <= 0) {
            throw new InvalidRequestException("Total memory size must be positive");
        }
        this.totalSizeKb = totalSizeKb;
        blocks.add(new MemoryBlock(0, totalSizeKb, true, null));
    }

    /** Allocates a block for the owner and returns it. */
    public synchronized MemoryBlock allocate(int sizeKb, AllocationStrategy strategy, String owner) {
        requirePositive(sizeKb);
        int index = findFreeBlock(sizeKb, strategy);
        if (index < 0) {
            throw new InsufficientMemoryException(
                    "No free block of " + sizeKb + " KB (largest free block is " + largestFreeBlockKb() + " KB)");
        }
        return carveOut(index, blocks.get(index).startAddress(), sizeKb, owner);
    }

    /** Releases the block that starts at the given address and merges it with free neighbours. */
    public synchronized void free(int startAddress) {
        int index = indexOfBlockStartingAt(startAddress);
        if (index < 0 || blocks.get(index).free()) {
            throw new InvalidRequestException("No allocated block starts at address " + startAddress);
        }
        MemoryBlock released = blocks.get(index);
        blocks.set(index, new MemoryBlock(released.startAddress(), released.sizeKb(), true, null));
        mergeWithNeighbours(index);
    }

    /**
     * Marks an exact range as allocated. Used to rebuild the simulation from the database
     * after a restart, so that every block returns to the address it had before.
     */
    public synchronized MemoryBlock reserve(int startAddress, int sizeKb, String owner) {
        requirePositive(sizeKb);
        for (int index = 0; index < blocks.size(); index++) {
            MemoryBlock block = blocks.get(index);
            boolean containsRange = block.free()
                    && block.startAddress() <= startAddress
                    && startAddress + sizeKb <= block.endAddress();
            if (containsRange) {
                return carveOut(index, startAddress, sizeKb, owner);
            }
        }
        throw new InvalidRequestException("Range " + startAddress + "+" + sizeKb + " KB is not free");
    }

    public synchronized boolean canAllocate(int sizeKb) {
        return sizeKb > 0 && largestFreeBlockKb() >= sizeKb;
    }

    public synchronized MemoryStatus status() {
        int freeKb = 0;
        int freeBlockCount = 0;
        for (MemoryBlock block : blocks) {
            if (block.free()) {
                freeKb += block.sizeKb();
                freeBlockCount++;
            }
        }
        int largestFree = largestFreeBlockKb();
        double utilization = 100.0 * (totalSizeKb - freeKb) / totalSizeKb;
        double fragmentation = freeKb == 0 ? 0.0 : 100.0 * (1.0 - (double) largestFree / freeKb);
        return new MemoryStatus(totalSizeKb, totalSizeKb - freeKb, freeKb,
                round(utilization), largestFree, freeBlockCount, round(fragmentation));
    }

    /** Returns a copy of the block list so callers cannot change the simulation by accident. */
    public synchronized List<MemoryBlock> blocks() {
        return List.copyOf(blocks);
    }

    public int totalSizeKb() {
        return totalSizeKb;
    }

    // First Fit stops at the first match. Best Fit scans everything and keeps the tightest match.
    private int findFreeBlock(int sizeKb, AllocationStrategy strategy) {
        int bestIndex = -1;
        for (int index = 0; index < blocks.size(); index++) {
            MemoryBlock block = blocks.get(index);
            if (!block.free() || block.sizeKb() < sizeKb) {
                continue;
            }
            if (strategy == AllocationStrategy.FIRST_FIT) {
                return index;
            }
            if (bestIndex < 0 || block.sizeKb() < blocks.get(bestIndex).sizeKb()) {
                bestIndex = index;
            }
        }
        return bestIndex;
    }

    // Splits the free block at 'index' into [free before] [allocated] [free after]; empty parts are skipped.
    private MemoryBlock carveOut(int index, int startAddress, int sizeKb, String owner) {
        MemoryBlock free = blocks.get(index);
        List<MemoryBlock> replacement = new ArrayList<>();
        if (startAddress > free.startAddress()) {
            replacement.add(new MemoryBlock(free.startAddress(), startAddress - free.startAddress(), true, null));
        }
        MemoryBlock allocated = new MemoryBlock(startAddress, sizeKb, false, owner);
        replacement.add(allocated);
        int allocatedEnd = startAddress + sizeKb;
        if (allocatedEnd < free.endAddress()) {
            replacement.add(new MemoryBlock(allocatedEnd, free.endAddress() - allocatedEnd, true, null));
        }
        blocks.remove(index);
        blocks.addAll(index, replacement);
        return allocated;
    }

    // Coalescing keeps the list tidy: two free blocks next to each other become one.
    private void mergeWithNeighbours(int index) {
        if (index + 1 < blocks.size() && blocks.get(index + 1).free()) {
            mergeWithNext(index);
        }
        if (index > 0 && blocks.get(index - 1).free()) {
            mergeWithNext(index - 1);
        }
    }

    private void mergeWithNext(int index) {
        MemoryBlock first = blocks.get(index);
        MemoryBlock second = blocks.remove(index + 1);
        blocks.set(index, new MemoryBlock(first.startAddress(), first.sizeKb() + second.sizeKb(), true, null));
    }

    private int indexOfBlockStartingAt(int startAddress) {
        for (int index = 0; index < blocks.size(); index++) {
            if (blocks.get(index).startAddress() == startAddress) {
                return index;
            }
        }
        return -1;
    }

    private int largestFreeBlockKb() {
        int largest = 0;
        for (MemoryBlock block : blocks) {
            if (block.free() && block.sizeKb() > largest) {
                largest = block.sizeKb();
            }
        }
        return largest;
    }

    private void requirePositive(int sizeKb) {
        if (sizeKb <= 0) {
            throw new InvalidRequestException("Requested size must be positive");
        }
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
