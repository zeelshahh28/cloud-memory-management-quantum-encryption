package com.zeelshah.cloudmemory.dto;

import jakarta.validation.constraints.NotNull;

public record StoreDataRequest(@NotNull String data) {
}
