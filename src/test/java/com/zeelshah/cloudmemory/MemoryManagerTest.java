package com.zeelshah.cloudmemory;

import com.zeelshah.cloudmemory.exception.InsufficientMemoryException;
import com.zeelshah.cloudmemory.exception.InvalidRequestException;
import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import com.zeelshah.cloudmemory.memory.MemoryBlock;
import com.zeelshah.cloudmemory.memory.MemoryManager;
import com.zeelshah.cloudmemory.memory.MemoryStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryManagerTest {

    private MemoryManager memory;

    @BeforeEach
    void createHundredKilobytesOfMemory() {
        memory = new MemoryManager(100);
    }

    /**
     * Leaves three holes behind: 30 KB at 10, 20 KB at 50 and a 20 KB tail at 80.
     * Layout: a(10) [hole 30] c(10) [hole 20] e(10) [tail 20]
     */
    private void createHoles() {
        memory.allocate(10, AllocationStrategy.FIRST_FIT, "a");
        MemoryBlock b = memory.allocate(30, AllocationStrategy.FIRST_FIT, "b");
        memory.allocate(10, AllocationStrategy.FIRST_FIT, "c");
        MemoryBlock d = memory.allocate(20, AllocationStrategy.FIRST_FIT, "d");
        memory.allocate(10, AllocationStrategy.FIRST_FIT, "e");
        memory.free(b.startAddress());
        memory.free(d.startAddress());
    }

    @Test
    void allocationSplitsTheFreeBlockAndUpdatesStatus() {
        MemoryBlock block = memory.allocate(40, AllocationStrategy.FIRST_FIT, "alice");

        assertEquals(0, block.startAddress());
        assertEquals("alice", block.owner());
        MemoryStatus status = memory.status();
        assertEquals(40, status.usedKb());
        assertEquals(60, status.freeKb());
        assertEquals(40.0, status.utilizationPercent());
        assertEquals(2, memory.blocks().size());
    }

    @Test
    void deallocationMergesNeighbouringFreeBlocks() {
        MemoryBlock first = memory.allocate(30, AllocationStrategy.FIRST_FIT, "alice");
        MemoryBlock second = memory.allocate(30, AllocationStrategy.FIRST_FIT, "bob");

        memory.free(first.startAddress());
        memory.free(second.startAddress());

        assertEquals(1, memory.blocks().size());
        assertTrue(memory.blocks().get(0).free());
        assertEquals(100, memory.status().largestFreeBlockKb());
    }

    @Test
    void firstFitTakesTheEarliestBlockThatIsBigEnough() {
        createHoles();

        MemoryBlock block = memory.allocate(15, AllocationStrategy.FIRST_FIT, "f");

        assertEquals(10, block.startAddress());
    }

    @Test
    void bestFitTakesTheSmallestBlockThatIsBigEnough() {
        createHoles();

        MemoryBlock block = memory.allocate(15, AllocationStrategy.BEST_FIT, "f");

        assertEquals(50, block.startAddress());
    }

    @Test
    void scatteredFreeMemoryShowsExternalFragmentation() {
        createHoles();

        MemoryStatus status = memory.status();

        assertEquals(70, status.freeKb());
        assertEquals(30, status.largestFreeBlockKb());
        assertEquals(3, status.freeBlockCount());
        assertEquals(57.14, status.externalFragmentationPercent());
        // 70 KB are free in total, yet a 40 KB request cannot be served
        assertThrows(InsufficientMemoryException.class,
                () -> memory.allocate(40, AllocationStrategy.FIRST_FIT, "g"));
    }

    @Test
    void freeingAnUnknownOrAlreadyFreeAddressIsRejected() {
        MemoryBlock block = memory.allocate(10, AllocationStrategy.FIRST_FIT, "alice");
        memory.free(block.startAddress());

        assertThrows(InvalidRequestException.class, () -> memory.free(block.startAddress()));
        assertThrows(InvalidRequestException.class, () -> memory.free(55));
    }

    @Test
    void nonPositiveSizesAreRejected() {
        assertThrows(InvalidRequestException.class,
                () -> memory.allocate(0, AllocationStrategy.FIRST_FIT, "alice"));
        assertThrows(InvalidRequestException.class,
                () -> memory.allocate(-5, AllocationStrategy.BEST_FIT, "alice"));
        assertThrows(InvalidRequestException.class, () -> new MemoryManager(0));
    }

    @Test
    void requestLargerThanTotalMemoryFails() {
        assertThrows(InsufficientMemoryException.class,
                () -> memory.allocate(101, AllocationStrategy.FIRST_FIT, "alice"));
    }

    @Test
    void reserveRestoresABlockAtItsOriginalAddress() {
        MemoryBlock restored = memory.reserve(40, 20, "alice");

        assertEquals(40, restored.startAddress());
        assertEquals(3, memory.blocks().size());
        assertFalse(memory.blocks().get(1).free());
        assertThrows(InvalidRequestException.class, () -> memory.reserve(50, 20, "bob"));
    }
}
