package com.zeelshah.cloudmemory.security;

import com.zeelshah.cloudmemory.model.Role;

/** The identity attached to a request after its token has been checked. */
public record AuthenticatedUser(String username, Role role) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
