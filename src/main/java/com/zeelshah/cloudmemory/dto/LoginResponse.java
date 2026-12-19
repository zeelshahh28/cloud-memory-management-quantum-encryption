package com.zeelshah.cloudmemory.dto;

import com.zeelshah.cloudmemory.model.Role;

public record LoginResponse(String token, String username, Role role, long expiresInMinutes) {
}
