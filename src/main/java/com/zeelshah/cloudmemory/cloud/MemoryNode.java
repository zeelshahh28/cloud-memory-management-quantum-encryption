package com.zeelshah.cloudmemory.cloud;

import com.zeelshah.cloudmemory.memory.MemoryManager;

/** One virtual machine of the simulated cloud. It owns a region of memory and can go offline. */
public class MemoryNode {

    private final String name;
    private final MemoryManager memory;
    private volatile boolean available = true;

    public MemoryNode(String name, int sizeKb) {
        this.name = name;
        this.memory = new MemoryManager(sizeKb);
    }

    public String name() {
        return name;
    }

    public MemoryManager memory() {
        return memory;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }
}
