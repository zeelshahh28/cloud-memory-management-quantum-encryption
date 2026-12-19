package com.zeelshah.cloudmemory.cloud;

import com.zeelshah.cloudmemory.memory.MemoryBlock;

/** Where a request ended up: the node that served it and the block it received there. */
public record CloudAllocation(String nodeName, MemoryBlock block) {
}
