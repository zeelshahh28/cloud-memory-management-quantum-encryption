package com.zeelshah.cloudmemory.service;

import com.zeelshah.cloudmemory.exception.UnauthorizedAccessException;
import com.zeelshah.cloudmemory.model.AccessGrant;
import com.zeelshah.cloudmemory.model.MemoryAllocation;
import com.zeelshah.cloudmemory.model.SecurityOperation;
import com.zeelshah.cloudmemory.repository.AccessGrantRepository;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import org.springframework.stereotype.Service;

/**
 * Decides who may touch a protected memory block.
 * <ul>
 *   <li>The owner can read, write, share and free the block.</li>
 *   <li>A user with a grant can read and/or write, as the owner allowed.</li>
 *   <li>An administrator can see that a block exists and free it, but cannot read its data.</li>
 * </ul>
 * Every refusal is written to the security log.
 */
@Service
public class AccessControlService {

    private final AccessGrantRepository grants;
    private final SecurityLogService securityLog;

    public AccessControlService(AccessGrantRepository grants, SecurityLogService securityLog) {
        this.grants = grants;
        this.securityLog = securityLog;
    }

    public void requireReadAccess(AuthenticatedUser user, MemoryAllocation allocation) {
        boolean allowed = isOwner(user, allocation)
                || grants.findByAllocationIdAndUserUsername(allocation.getId(), user.username())
                        .map(AccessGrant::canRead).orElse(false);
        requireAllowed(allowed, user, allocation, "read data of");
    }

    public void requireWriteAccess(AuthenticatedUser user, MemoryAllocation allocation) {
        boolean allowed = isOwner(user, allocation)
                || grants.findByAllocationIdAndUserUsername(allocation.getId(), user.username())
                        .map(AccessGrant::canWrite).orElse(false);
        requireAllowed(allowed, user, allocation, "write data to");
    }

    public void requireOwner(AuthenticatedUser user, MemoryAllocation allocation, String action) {
        requireAllowed(isOwner(user, allocation), user, allocation, action);
    }

    public void requireOwnerOrAdmin(AuthenticatedUser user, MemoryAllocation allocation, String action) {
        requireAllowed(isOwner(user, allocation) || user.isAdmin(), user, allocation, action);
    }

    /** Anyone who may see that the block exists: owner, administrator, or a user with a grant. */
    public void requireVisible(AuthenticatedUser user, MemoryAllocation allocation) {
        boolean allowed = isOwner(user, allocation) || user.isAdmin()
                || grants.findByAllocationIdAndUserUsername(allocation.getId(), user.username()).isPresent();
        requireAllowed(allowed, user, allocation, "view");
    }

    public void requireAdmin(AuthenticatedUser user, String action) {
        if (!user.isAdmin()) {
            securityLog.record(user.username(), SecurityOperation.ACCESS_DENIED, false,
                    "Administrator rights required to " + action);
            throw new UnauthorizedAccessException("Administrator rights are required");
        }
    }

    private boolean isOwner(AuthenticatedUser user, MemoryAllocation allocation) {
        return allocation.getOwner().getUsername().equals(user.username());
    }

    private void requireAllowed(boolean allowed, AuthenticatedUser user, MemoryAllocation allocation, String action) {
        if (!allowed) {
            securityLog.record(user.username(), SecurityOperation.ACCESS_DENIED, false,
                    "Tried to " + action + " allocation " + allocation.getId());
            throw new UnauthorizedAccessException("You are not allowed to " + action + " this memory block");
        }
    }
}
