package com.zeelshah.cloudmemory.service;

import com.zeelshah.cloudmemory.dto.SecurityLogResponse;
import com.zeelshah.cloudmemory.model.SecurityLogEntry;
import com.zeelshah.cloudmemory.model.SecurityOperation;
import com.zeelshah.cloudmemory.repository.SecurityLogRepository;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SecurityLogService {

    private static final int MAX_ENTRIES = 200;

    private final SecurityLogRepository repository;

    public SecurityLogService(SecurityLogRepository repository) {
        this.repository = repository;
    }

    /**
     * Writes in its own transaction on purpose. Denied requests throw an exception, which rolls back
     * the caller's transaction; the record of the denial must survive that rollback.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String username, SecurityOperation operation, boolean success, String details) {
        repository.save(new SecurityLogEntry(username, operation, success, details));
    }

    /** Administrators see every event, other users only their own. */
    @Transactional(readOnly = true)
    public List<SecurityLogResponse> recentEntries(AuthenticatedUser user) {
        PageRequest latest = PageRequest.of(0, MAX_ENTRIES);
        List<SecurityLogEntry> entries = user.isAdmin()
                ? repository.findAllByOrderByTimestampDescIdDesc(latest)
                : repository.findByUsernameOrderByTimestampDescIdDesc(user.username(), latest);
        return entries.stream().map(SecurityLogResponse::from).toList();
    }
}
