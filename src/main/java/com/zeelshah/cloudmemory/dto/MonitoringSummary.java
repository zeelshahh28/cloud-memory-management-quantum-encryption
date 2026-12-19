package com.zeelshah.cloudmemory.dto;

import com.zeelshah.cloudmemory.cloud.NodeStatus;
import com.zeelshah.cloudmemory.memory.MemoryStatus;

import java.util.List;

public record MonitoringSummary(
        MemoryStatus overall,
        List<NodeStatus> nodes,
        long activeAllocations,
        long freedAllocations) {
}
