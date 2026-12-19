package com.zeelshah.cloudmemory.memory;

/**
 * One contiguous region of simulated memory. Sizes are in kilobytes.
 * The block is immutable: splitting or merging replaces it with new blocks.
 *
 * @param startAddress offset of the first kilobyte of the block
 * @param sizeKb       length of the block
 * @param free         true when no one owns the block
 * @param owner        name of the user holding the block, null when free
 */
public record MemoryBlock(int startAddress, int sizeKb, boolean free, String owner) {

    public int endAddress() {
        return startAddress + sizeKb;
    }
}
