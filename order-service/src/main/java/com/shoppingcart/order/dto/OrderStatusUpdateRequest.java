package com.shoppingcart.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record OrderStatusUpdateRequest(
        @NotBlank(message = "status is required")
        @Pattern(
                regexp = "PLACED|CONFIRMED|SHIPPED|DELIVERED|CANCELLED",
                message = "status must be one of: PLACED, CONFIRMED, SHIPPED, DELIVERED, CANCELLED"
        )
        String status
) {
}
