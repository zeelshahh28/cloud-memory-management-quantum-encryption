package com.zeelshah.cloudmemory.dto;

import jakarta.validation.constraints.NotBlank;

public record PermissionRequest(@NotBlank String username, boolean canRead, boolean canWrite) {
}
