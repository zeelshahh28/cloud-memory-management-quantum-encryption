package com.zeelshah.cloudmemory.repository;

import com.zeelshah.cloudmemory.model.AllocationStatus;
import com.zeelshah.cloudmemory.model.MemoryAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemoryAllocationRepository extends JpaRepository<MemoryAllocation, Long> {

    List<MemoryAllocation> findAllByOrderByCreatedAtDesc();

    List<MemoryAllocation> findByOwnerUsernameOrderByCreatedAtDesc(String username);

    List<MemoryAllocation> findByStatus(AllocationStatus status);

    long countByStatus(AllocationStatus status);
}
