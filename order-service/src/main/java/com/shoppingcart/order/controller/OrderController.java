package com.shoppingcart.order.controller;

import com.shoppingcart.order.model.Order;
import com.shoppingcart.order.model.OrderItem;
import com.shoppingcart.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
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
            @RequestBody @NotEmpty(message = "Order must contain at least one item") List<@Valid OrderItem> items
    ) {
        return orderService.placeOrder(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                items
        );
    }
}
