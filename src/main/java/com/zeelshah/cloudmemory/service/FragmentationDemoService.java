package com.zeelshah.cloudmemory.service;

import com.zeelshah.cloudmemory.dto.StrategyDemoResult;
import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import com.zeelshah.cloudmemory.memory.MemoryBlock;
import com.zeelshah.cloudmemory.memory.MemoryManager;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * A fixed experiment that shows how First Fit and Best Fit differ. It runs on a throw-away
 * 100 KB memory region and does not touch the real simulation or the database.
 */
@Service
public class FragmentationDemoService {

    private static final int SMALL_REQUEST_KB = 15;
    private static final int LARGE_REQUEST_KB = 25;

    public List<StrategyDemoResult> compareStrategies() {
        return List.of(run(AllocationStrategy.FIRST_FIT), run(AllocationStrategy.BEST_FIT));
    }

    private StrategyDemoResult run(AllocationStrategy strategy) {
        MemoryManager memory = new MemoryManager(100);

        // Fill the region, then free two blocks to leave holes of 30 KB (at 10) and 20 KB (at 50) plus a 20 KB tail.
        memory.allocate(10, AllocationStrategy.FIRST_FIT, "demo");
        MemoryBlock b = memory.allocate(30, AllocationStrategy.FIRST_FIT, "demo");
        memory.allocate(10, AllocationStrategy.FIRST_FIT, "demo");
        MemoryBlock d = memory.allocate(20, AllocationStrategy.FIRST_FIT, "demo");
        memory.allocate(10, AllocationStrategy.FIRST_FIT, "demo");
        memory.free(b.startAddress());
        memory.free(d.startAddress());

        MemoryBlock placed = memory.allocate(SMALL_REQUEST_KB, strategy, "demo");
        return new StrategyDemoResult(strategy, placed.startAddress(), memory.blocks(),
                memory.status(), memory.canAllocate(LARGE_REQUEST_KB));
    }
}
