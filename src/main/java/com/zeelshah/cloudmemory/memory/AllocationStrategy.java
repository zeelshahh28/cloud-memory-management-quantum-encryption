package com.zeelshah.cloudmemory.memory;

/** Policies used to choose a free block for a new request. */
public enum AllocationStrategy {

    /** Take the first free block, scanning from address 0, that is large enough. */
    FIRST_FIT,

    /** Take the smallest free block that is still large enough. */
    BEST_FIT
}
