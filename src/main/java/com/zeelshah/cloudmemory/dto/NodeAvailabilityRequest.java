package com.zeelshah.cloudmemory.dto;

import jakarta.validation.constraints.NotNull;

public record NodeAvailabilityRequest(@NotNull Boolean available) {
}
