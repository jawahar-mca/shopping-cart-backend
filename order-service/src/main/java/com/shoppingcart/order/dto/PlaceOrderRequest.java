package com.shoppingcart.order.dto;

import com.shoppingcart.order.model.OrderItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record PlaceOrderRequest(
        @NotEmpty(message = "Order must contain at least one item")
        List<@Valid OrderItem> items
) {
}
