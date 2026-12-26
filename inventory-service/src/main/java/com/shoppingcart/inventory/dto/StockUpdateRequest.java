package com.shoppingcart.inventory.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record StockUpdateRequest(
        @NotNull(message = "availableQty is required")
        @Min(value = 0, message = "availableQty cannot be negative")
        Integer availableQty
) {
}
