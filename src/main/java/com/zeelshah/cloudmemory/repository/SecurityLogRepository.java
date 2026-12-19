package com.zeelshah.cloudmemory.repository;

import com.zeelshah.cloudmemory.model.SecurityLogEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SecurityLogRepository extends JpaRepository<SecurityLogEntry, Long> {

    List<SecurityLogEntry> findAllByOrderByTimestampDescIdDesc(Pageable page);

    List<SecurityLogEntry> findByUsernameOrderByTimestampDescIdDesc(String username, Pageable page);
}
