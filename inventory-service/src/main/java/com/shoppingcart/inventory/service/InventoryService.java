package com.shoppingcart.inventory.service;

import com.shoppingcart.inventory.model.InventoryItem;
import com.shoppingcart.inventory.repository.InventoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;

    public InventoryService(InventoryRepository inventoryRepository) {
        this.inventoryRepository = inventoryRepository;
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> findAll() {
        return inventoryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public InventoryItem getByProductId(Long productId) {
        // Return a zero-stock placeholder for newly added products that do not yet have a row.
        return inventoryRepository.findByProductId(productId)
                .orElseGet(() -> {
                    InventoryItem empty = new InventoryItem();
                    empty.setProductId(productId);
                    empty.setAvailableQty(0);
                    empty.setReservedQty(0);
                    empty.setUpdatedAt(Instant.now());
                    return empty;
                });
    }

    private InventoryItem getExistingByProductId(Long productId) {
        return inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Inventory not found for productId: " + productId));
    }

    @Transactional
    public InventoryItem upsertStock(Long productId, Integer quantity) {
        if (quantity == null || quantity < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "availableQty cannot be negative");
        }
        InventoryItem item = inventoryRepository.findByProductId(productId)
                .orElseGet(() -> {
                    InventoryItem created = new InventoryItem();
                    created.setProductId(productId);
                    created.setReservedQty(0);
                    return created;
                });
        item.setAvailableQty(quantity);
        item.setUpdatedAt(Instant.now());
        return inventoryRepository.save(item);
    }

    @Transactional
    public InventoryItem reserve(Long productId, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be greater than 0");
        }
        InventoryItem item = getExistingByProductId(productId);
        if (item.getAvailableQty() < quantity) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Insufficient stock for productId: " + productId);
        }
        item.setAvailableQty(item.getAvailableQty() - quantity);
        item.setReservedQty(item.getReservedQty() + quantity);
        item.setUpdatedAt(Instant.now());
        return inventoryRepository.save(item);
    }

    @Transactional
    public InventoryItem release(Long productId, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be greater than 0");
        }
        InventoryItem item = getExistingByProductId(productId);
        int toRelease = Math.min(quantity, item.getReservedQty());
        item.setReservedQty(item.getReservedQty() - toRelease);
        item.setAvailableQty(item.getAvailableQty() + toRelease);
        item.setUpdatedAt(Instant.now());
        return inventoryRepository.save(item);
    }

    @Transactional
    public void deleteByProductId(Long productId) {
        InventoryItem item = getExistingByProductId(productId);
        if (item.getReservedQty() > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot delete inventory while " + item.getReservedQty() + " unit(s) are reserved for productId: " + productId);
        }
        inventoryRepository.delete(item);
    }
}
