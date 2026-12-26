package com.shoppingcart.order.service;

import com.shoppingcart.order.analytics.BigQueryAnalyticsService;
import com.shoppingcart.order.model.Order;
import com.shoppingcart.order.model.OrderItem;
import com.shoppingcart.order.repository.OrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final BigQueryAnalyticsService bigQueryAnalyticsService;

    public OrderService(OrderRepository orderRepository, BigQueryAnalyticsService bigQueryAnalyticsService) {
        this.orderRepository = orderRepository;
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
    }
}
