package com.zeelshah.cloudmemory.cloud;

import com.zeelshah.cloudmemory.exception.InsufficientMemoryException;
import com.zeelshah.cloudmemory.exception.InvalidRequestException;
import com.zeelshah.cloudmemory.exception.NodeUnavailableException;
import com.zeelshah.cloudmemory.exception.ResourceNotFoundException;
import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import com.zeelshah.cloudmemory.memory.MemoryBlock;
import com.zeelshah.cloudmemory.memory.MemoryManager;
import com.zeelshah.cloudmemory.memory.MemoryStatus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A pool of simulated memory nodes. Each request goes to the least loaded node
 * that is online and has a block big enough, which spreads the load evenly.
 * This is a local simulation; nothing here talks to a real cloud provider.
 */
public class CloudMemoryPool {

    private final Map<String, MemoryNode> nodes = new LinkedHashMap<>();

    public void addNode(String name, int sizeKb) {
        if (nodes.containsKey(name)) {
            throw new InvalidRequestException("Node already exists: " + name);
        }
        nodes.put(name, new MemoryNode(name, sizeKb));
    }

    public CloudAllocation allocate(int sizeKb, AllocationStrategy strategy, String owner) {
        MemoryNode target = chooseLeastLoadedNode(sizeKb);
        MemoryBlock block = target.memory().allocate(sizeKb, strategy, owner);
        return new CloudAllocation(target.name(), block);
    }

    public void free(String nodeName, int startAddress) {
        requireOnline(nodeName).memory().free(startAddress);
    }

    /** Puts a block back at its old address after a restart. Works even if the node is offline. */
    public void restore(String nodeName, int startAddress, int sizeKb, String owner) {
        findNode(nodeName).memory().reserve(startAddress, sizeKb, owner);
    }

    public void setAvailability(String nodeName, boolean available) {
        findNode(nodeName).setAvailable(available);
    }

    public boolean isNodeAvailable(String nodeName) {
        return findNode(nodeName).isAvailable();
    }

    public List<NodeStatus> nodeStatuses() {
        List<NodeStatus> statuses = new ArrayList<>();
        for (MemoryNode node : nodes.values()) {
            statuses.add(new NodeStatus(node.name(), node.isAvailable(), node.memory().status()));
        }
        return statuses;
    }

    /** Totals across all nodes, including offline ones. */
    public MemoryStatus overallStatus() {
        int total = 0;
        int used = 0;
        int largestFree = 0;
        int freeBlocks = 0;
        for (MemoryNode node : nodes.values()) {
            MemoryStatus status = node.memory().status();
            total += status.totalKb();
            used += status.usedKb();
            freeBlocks += status.freeBlockCount();
            largestFree = Math.max(largestFree, status.largestFreeBlockKb());
        }
        int free = total - used;
        double utilization = total == 0 ? 0 : Math.round(10000.0 * used / total) / 100.0;
        double fragmentation = free == 0 ? 0 : Math.round(10000.0 * (1.0 - (double) largestFree / free)) / 100.0;
        return new MemoryStatus(total, used, free, utilization, largestFree, freeBlocks, fragmentation);
    }

    public boolean hasNode(String nodeName) {
        return nodes.containsKey(nodeName);
    }

    public MemoryManager memoryOf(String nodeName) {
        return findNode(nodeName).memory();
    }

    private MemoryNode chooseLeastLoadedNode(int sizeKb) {
        MemoryNode best = null;
        double bestUtilization = Double.MAX_VALUE;
        for (MemoryNode node : nodes.values()) {
            if (!node.isAvailable() || !node.memory().canAllocate(sizeKb)) {
                continue;
            }
            double utilization = node.memory().status().utilizationPercent();
            if (utilization < bestUtilization) {
                best = node;
                bestUtilization = utilization;
            }
        }
        if (best == null) {
            throw new InsufficientMemoryException(
                    "No online node has a free block of " + sizeKb + " KB");
        }
        return best;
    }

    private MemoryNode findNode(String nodeName) {
        MemoryNode node = nodes.get(nodeName);
        if (node == null) {
            throw new ResourceNotFoundException("Unknown node: " + nodeName);
        }
        return node;
    }

    private MemoryNode requireOnline(String nodeName) {
        MemoryNode node = findNode(nodeName);
        if (!node.isAvailable()) {
            throw new NodeUnavailableException("Node " + nodeName + " is offline");
        }
        return node;
    }
}
