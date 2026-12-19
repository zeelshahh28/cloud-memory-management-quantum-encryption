package com.zeelshah.cloudmemory.repository;

import com.zeelshah.cloudmemory.model.AccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccessGrantRepository extends JpaRepository<AccessGrant, Long> {

    Optional<AccessGrant> findByAllocationIdAndUserUsername(Long allocationId, String username);

    List<AccessGrant> findByUserUsername(String username);

    void deleteByAllocationId(Long allocationId);
}
