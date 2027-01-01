package com.shoppingcart.order.service;

import com.shoppingcart.order.analytics.BigQueryAnalyticsService;
import com.shoppingcart.order.client.InventoryClient;
import com.shoppingcart.order.model.Order;
import com.shoppingcart.order.model.OrderItem;
import com.shoppingcart.order.repository.OrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class OrderService {

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "PLACED", Set.of("CONFIRMED", "CANCELLED"),
            "CONFIRMED", Set.of("SHIPPED", "CANCELLED"),
            "SHIPPED", Set.of("DELIVERED"),
            "DELIVERED", Set.of(),
            "CANCELLED", Set.of()
    );

    private final OrderRepository orderRepository;
    private final InventoryClient inventoryClient;
    private final BigQueryAnalyticsService bigQueryAnalyticsService;

    public OrderService(
            OrderRepository orderRepository,
            InventoryClient inventoryClient,
            BigQueryAnalyticsService bigQueryAnalyticsService
    ) {
        this.orderRepository = orderRepository;
        this.inventoryClient = inventoryClient;
        this.bigQueryAnalyticsService = bigQueryAnalyticsService;
    }

    @Transactional(readOnly = true)
    public List<Order> getOrdersForUser(String userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public Order getOrderById(String userId, Long id) {
        return orderRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Order not found: " + id));
    }

    @Transactional
    public Order placeOrder(String userId, String userEmail, List<OrderItem> incomingItems) {
        if (incomingItems == null || incomingItems.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order must contain at least one item");
        }

        // Reserve stock in inventory-service for each item; compensate if any later step fails.
        List<OrderItem> reserved = new ArrayList<>();
        try {
            for (OrderItem incoming : incomingItems) {
                inventoryClient.reserveStock(incoming.getProductId(), incoming.getQuantity());
                reserved.add(incoming);
            }

            Order order = new Order();
            order.setUserId(userId);
            order.setUserEmail(userEmail);
            order.setStatus("PLACED");

            BigDecimal total = BigDecimal.ZERO;
            for (OrderItem incoming : incomingItems) {
                OrderItem item = new OrderItem();
                item.setProductId(incoming.getProductId());
                item.setProductName(incoming.getProductName());
                item.setUnitPrice(incoming.getUnitPrice().setScale(2, RoundingMode.HALF_UP));
                item.setQuantity(incoming.getQuantity());
                order.addItem(item);

                BigDecimal lineTotal = item.getUnitPrice()
                        .multiply(BigDecimal.valueOf(item.getQuantity()));
                total = total.add(lineTotal);
            }

            order.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
            Order saved = orderRepository.save(order);

            // Stream analytics event to BigQuery without storing PII email in the warehouse row.
            bigQueryAnalyticsService.publishOrderPlaced(saved);
            return saved;
        } catch (RuntimeException ex) {
            for (OrderItem item : reserved) {
                inventoryClient.releaseStock(item.getProductId(), item.getQuantity());
            }
            throw ex;
        }
    }

    @Transactional
    public Order updateStatus(String userId, Long id, String newStatus) {
        Order order = getOrderById(userId, id);
        String target = newStatus.toUpperCase();
        String current = order.getStatus().toUpperCase();

        if (current.equals(target)) {
            return order;
        }

        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(target)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot transition order " + id + " from " + current + " to " + target);
        }

        order.setStatus(target);
        Order saved = orderRepository.save(order);

        if ("CANCELLED".equals(target)) {
            for (OrderItem item : saved.getItems()) {
                inventoryClient.releaseStock(item.getProductId(), item.getQuantity());
            }
        }

        bigQueryAnalyticsService.publishOrderPlaced(saved);
        return saved;
    }

    @Transactional
    public Order cancelOrder(String userId, Long id) {
        return updateStatus(userId, id, "CANCELLED");
    }
}
