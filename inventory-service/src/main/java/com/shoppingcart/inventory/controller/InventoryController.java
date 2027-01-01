package com.shoppingcart.inventory.controller;

import com.shoppingcart.inventory.dto.QuantityRequest;
import com.shoppingcart.inventory.dto.StockUpdateRequest;
import com.shoppingcart.inventory.model.InventoryItem;
import com.shoppingcart.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public List<InventoryItem> getAll() {
        return inventoryService.findAll();
    }

    @GetMapping("/{productId}")
    public InventoryItem getByProductId(@PathVariable Long productId) {
        return inventoryService.getByProductId(productId);
    }

    @PutMapping("/{productId}")
    public InventoryItem setStock(@PathVariable Long productId, @Valid @RequestBody StockUpdateRequest body) {
        return inventoryService.upsertStock(productId, body.availableQty());
    }

    @PostMapping("/{productId}/reserve")
    public InventoryItem reserve(@PathVariable Long productId, @Valid @RequestBody QuantityRequest body) {
        return inventoryService.reserve(productId, body.quantity());
    }

    @PostMapping("/{productId}/release")
    public InventoryItem release(@PathVariable Long productId, @Valid @RequestBody QuantityRequest body) {
        return inventoryService.release(productId, body.quantity());
    }

    @DeleteMapping("/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long productId) {
        inventoryService.deleteByProductId(productId);
    }
}
