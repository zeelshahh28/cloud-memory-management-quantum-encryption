package com.zeelshah.cloudmemory.cloud;

import com.zeelshah.cloudmemory.memory.MemoryStatus;

public record NodeStatus(String name, boolean available, MemoryStatus memory) {
}
