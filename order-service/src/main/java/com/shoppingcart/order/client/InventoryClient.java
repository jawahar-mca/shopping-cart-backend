package com.shoppingcart.order.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@Component
public class InventoryClient {

    private static final Logger log = LoggerFactory.getLogger(InventoryClient.class);
    private static final String HEADER_SERVERLESS_AUTH = "X-Serverless-Authorization";

    private final RestClient restClient;
    private final String inventoryBaseUrl;
    private final CloudRunIdTokenProvider idTokenProvider;

    public InventoryClient(
            @Value("${services.inventory.url:http://localhost:8082}") String inventoryBaseUrl,
            CloudRunIdTokenProvider idTokenProvider
    ) {
        this.inventoryBaseUrl = inventoryBaseUrl;
        this.idTokenProvider = idTokenProvider;
        this.restClient = RestClient.builder()
                .baseUrl(inventoryBaseUrl)
                .build();
    }

    public void reserveStock(Long productId, Integer quantity) {
        try {
            var request = restClient.post()
                    .uri("/api/inventory/{productId}/reserve", productId)
                    .contentType(MediaType.APPLICATION_JSON);
            idTokenProvider.getBearerToken(inventoryBaseUrl)
                    .ifPresent(token -> request.header(HEADER_SERVERLESS_AUTH, "Bearer " + token));
            request.body(Map.of("quantity", quantity))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient stock for productId: " + productId);
            }
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "No inventory record found for productId: " + productId);
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Failed to reserve stock for productId " + productId + ": HTTP " + ex.getStatusCode().value());
        }
    }

    public void releaseStock(Long productId, Integer quantity) {
        try {
            var request = restClient.post()
                    .uri("/api/inventory/{productId}/release", productId)
                    .contentType(MediaType.APPLICATION_JSON);
            idTokenProvider.getBearerToken(inventoryBaseUrl)
                    .ifPresent(token -> request.header(HEADER_SERVERLESS_AUTH, "Bearer " + token));
            request.body(Map.of("quantity", quantity))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            // Log instead of failing order cancellation or rollback cleanup.
            log.warn("Failed to release {} unit(s) for productId {}: {}",
                    quantity, productId, ex.getMessage());
        }
    }
}
