package com.shoppingcart.order.controller;

import com.shoppingcart.order.dto.OrderStatusUpdateRequest;
import com.shoppingcart.order.dto.PlaceOrderRequest;
import com.shoppingcart.order.model.Order;
import com.shoppingcart.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public List<Order> getMyOrders(@AuthenticationPrincipal Jwt jwt) {
        return orderService.getOrdersForUser(jwt.getSubject());
    }

    @GetMapping("/{id}")
    public Order getOrderById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return orderService.getOrderById(jwt.getSubject(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Order placeOrder(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PlaceOrderRequest request
    ) {
        return orderService.placeOrder(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                request.items()
        );
    }

    @PatchMapping("/{id}/status")
    public Order updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody OrderStatusUpdateRequest request
    ) {
        return orderService.updateStatus(jwt.getSubject(), id, request.status());
    }

    @DeleteMapping("/{id}")
    public Order cancelOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id
    ) {
        // Soft-cancel instead of hard-delete to preserve order history and BigQuery analytics accuracy.
        return orderService.cancelOrder(jwt.getSubject(), id);
    }
}
