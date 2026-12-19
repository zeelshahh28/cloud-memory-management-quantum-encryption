package com.zeelshah.cloudmemory;

import com.zeelshah.cloudmemory.cloud.CloudAllocation;
import com.zeelshah.cloudmemory.cloud.CloudMemoryPool;
import com.zeelshah.cloudmemory.exception.InsufficientMemoryException;
import com.zeelshah.cloudmemory.exception.InvalidRequestException;
import com.zeelshah.cloudmemory.exception.NodeUnavailableException;
import com.zeelshah.cloudmemory.exception.ResourceNotFoundException;
import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import com.zeelshah.cloudmemory.memory.MemoryStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CloudMemoryPoolTest {

    private CloudMemoryPool pool;

    @BeforeEach
    void createThreeNodes() {
        pool = new CloudMemoryPool();
        pool.addNode("node-1", 100);
        pool.addNode("node-2", 100);
        pool.addNode("node-3", 200);
    }

    @Test
    void requestsAreSpreadAcrossLessLoadedNodes() {
        CloudAllocation first = pool.allocate(50, AllocationStrategy.FIRST_FIT, "alice");
        CloudAllocation second = pool.allocate(50, AllocationStrategy.FIRST_FIT, "alice");
        CloudAllocation third = pool.allocate(50, AllocationStrategy.FIRST_FIT, "alice");

        // node-1 is chosen first (all empty), then node-2 and node-3 are less loaded than node-1
        assertEquals("node-1", first.nodeName());
        assertNotEquals(first.nodeName(), second.nodeName());
        assertNotEquals(second.nodeName(), third.nodeName());
    }

    @Test
    void offlineNodesAreSkipped() {
        pool.setAvailability("node-1", false);
        pool.setAvailability("node-2", false);

        CloudAllocation allocation = pool.allocate(10, AllocationStrategy.FIRST_FIT, "alice");

        assertEquals("node-3", allocation.nodeName());
    }

    @Test
    void requestFailsWhenNoOnlineNodeCanServeIt() {
        pool.setAvailability("node-3", false);

        assertThrows(InsufficientMemoryException.class,
                () -> pool.allocate(150, AllocationStrategy.FIRST_FIT, "alice"));
    }

    @Test
    void freeingOnAnOfflineNodeIsRefused() {
        CloudAllocation allocation = pool.allocate(10, AllocationStrategy.FIRST_FIT, "alice");
        pool.setAvailability(allocation.nodeName(), false);

        assertThrows(NodeUnavailableException.class,
                () -> pool.free(allocation.nodeName(), allocation.block().startAddress()));
    }

    @Test
    void overallStatusAddsUpAllNodes() {
        pool.allocate(50, AllocationStrategy.FIRST_FIT, "alice");

        MemoryStatus status = pool.overallStatus();

        assertEquals(400, status.totalKb());
        assertEquals(50, status.usedKb());
        assertEquals(12.5, status.utilizationPercent());
    }

    @Test
    void unknownNodesAndDuplicateNamesAreRejected() {
        assertThrows(ResourceNotFoundException.class, () -> pool.setAvailability("node-9", true));
        assertThrows(InvalidRequestException.class, () -> pool.addNode("node-1", 10));
    }
}
