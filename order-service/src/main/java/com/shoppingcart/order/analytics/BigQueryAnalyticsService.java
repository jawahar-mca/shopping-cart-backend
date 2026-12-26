package com.shoppingcart.order.analytics;

import com.google.cloud.bigquery.BigQuery;
import com.google.cloud.bigquery.BigQueryError;
import com.google.cloud.bigquery.BigQueryOptions;
import com.google.cloud.bigquery.InsertAllRequest;
import com.google.cloud.bigquery.InsertAllResponse;
import com.google.cloud.bigquery.TableId;
import com.shoppingcart.order.model.Order;
import com.shoppingcart.order.model.OrderItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Streams placed order events to Google BigQuery using Application Default Credentials (ADC).
 * Disabled by default for local development (BIGQUERY_ENABLED=false) and enabled on Cloud Run.
 */
@Service
public class BigQueryAnalyticsService {

    private static final Logger log = LoggerFactory.getLogger(BigQueryAnalyticsService.class);

    private final boolean enabled;
    private final String projectId;
    private final String dataset;
    private final String table;
    private BigQuery bigQueryClient;

    public BigQueryAnalyticsService(
            @Value("${gcp.bigquery.enabled:false}") boolean enabled,
            @Value("${gcp.project-id:}") String projectId,
            @Value("${gcp.bigquery.dataset:shopping_analytics}") String dataset,
            @Value("${gcp.bigquery.table:order_events}") String table
    ) {
        this.enabled = enabled;
        this.projectId = projectId;
        this.dataset = dataset;
        this.table = table;
    }

    public void publishOrderPlaced(Order order) {
        if (!enabled) {
            log.debug("BigQuery streaming disabled; skipping analytics event for order {}", order.getId());
            return;
        }
        try {
            BigQuery client = getClient();
            TableId tableId = (projectId != null && !projectId.isBlank())
                    ? TableId.of(projectId, dataset, table)
                    : TableId.of(dataset, table);

            Map<String, Object> row = buildOrderRow(order);
            String insertId = "order-" + order.getId() + "-" + order.getStatus();

            InsertAllRequest request = InsertAllRequest.newBuilder(tableId)
                    .addRow(insertId, row)
                    .build();

            InsertAllResponse response = client.insertAll(request);
            if (response.hasErrors()) {
                for (Map.Entry<Long, List<BigQueryError>> entry : response.getInsertErrors().entrySet()) {
                    log.error("BigQuery insert error for order {} row {}: {}",
                            order.getId(), entry.getKey(), entry.getValue());
                }
            } else {
                log.info("Published order {} event to BigQuery table {}.{}", order.getId(), dataset, table);
            }
        } catch (Exception ex) {
            // Analytics failures must never roll back or break customer checkout.
            log.error("Failed to publish order {} event to BigQuery: {}", order.getId(), ex.getMessage(), ex);
        }
    }

    private synchronized BigQuery getClient() {
        if (bigQueryClient == null) {
            BigQueryOptions.Builder builder = BigQueryOptions.newBuilder();
            if (projectId != null && !projectId.isBlank()) {
                builder.setProjectId(projectId);
            }
            bigQueryClient = builder.build().getService();
        }
        return bigQueryClient;
    }

    private Map<String, Object> buildOrderRow(Order order) {
        int totalUnits = order.getItems().stream()
                .mapToInt(item -> item.getQuantity() != null ? item.getQuantity() : 0)
                .sum();

        List<Map<String, Object>> lineItems = order.getItems().stream()
                .map(this::toLineItemMap)
                .toList();

        Map<String, Object> row = new HashMap<>();
        row.put("order_id", order.getId());
        row.put("user_id", order.getUserId());
        row.put("status", order.getStatus());
        row.put("total_amount", order.getTotalAmount() != null ? order.getTotalAmount().doubleValue() : 0.0);
        row.put("item_count", order.getItems().size());
        row.put("total_units", totalUnits);
        row.put("currency", "USD");
        row.put("order_timestamp", order.getCreatedAt().toString());
        row.put("items", lineItems);
        return row;
    }

    private Map<String, Object> toLineItemMap(OrderItem item) {
        BigDecimal lineTotal = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
        Map<String, Object> map = new HashMap<>();
        map.put("product_id", item.getProductId());
        map.put("product_name", item.getProductName());
        map.put("unit_price", item.getUnitPrice().doubleValue());
        map.put("quantity", item.getQuantity());
        map.put("line_total", lineTotal.doubleValue());
        return map;
    }
}
