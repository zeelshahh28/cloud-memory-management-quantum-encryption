package com.zeelshah.cloudmemory.service;

import com.zeelshah.cloudmemory.cloud.CloudMemoryPool;
import com.zeelshah.cloudmemory.cloud.NodeStatus;
import com.zeelshah.cloudmemory.dto.MonitoringSummary;
import com.zeelshah.cloudmemory.model.AllocationStatus;
import com.zeelshah.cloudmemory.repository.MemoryAllocationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MonitoringService {

    private final CloudMemoryPool pool;
    private final MemoryAllocationRepository allocations;

    public MonitoringService(CloudMemoryPool pool, MemoryAllocationRepository allocations) {
        this.pool = pool;
        this.allocations = allocations;
    }

    @Transactional(readOnly = true)
    public MonitoringSummary summary() {
        return new MonitoringSummary(
                pool.overallStatus(),
                pool.nodeStatuses(),
                allocations.countByStatus(AllocationStatus.ALLOCATED),
                allocations.countByStatus(AllocationStatus.FREED));
    }

    public List<NodeStatus> nodes() {
        return pool.nodeStatuses();
    }
}
