package com.shoppingcart.cart.service;

import com.shoppingcart.cart.model.CartItem;
import com.shoppingcart.cart.repository.CartRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
public class CartService {

    private final CartRepository cartRepository;

    public CartService(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    @Transactional(readOnly = true)
    public List<CartItem> getCart(String userId) {
        return cartRepository.findByUserId(userId);
    }

    @Transactional
    public CartItem addItem(String userId, CartItem incoming) {
        CartItem item = cartRepository.findByUserIdAndProductId(userId, incoming.getProductId())
                .map(existing -> {
                    existing.setQuantity(existing.getQuantity() + incoming.getQuantity());
                    existing.setUnitPrice(incoming.getUnitPrice());
                    existing.setProductName(incoming.getProductName());
                    existing.setUpdatedAt(Instant.now());
                    return existing;
                })
                .orElseGet(() -> {
                    incoming.setId(null);
                    incoming.setUserId(userId);
                    incoming.setUpdatedAt(Instant.now());
                    return incoming;
                });

        return cartRepository.save(item);
    }

    @Transactional
    public CartItem updateQuantity(String userId, Long productId, Integer quantity) {
        if (quantity == null || quantity < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be at least 1");
        }
        CartItem item = cartRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Item not found in cart for productId: " + productId));
        item.setQuantity(quantity);
        item.setUpdatedAt(Instant.now());
        return cartRepository.save(item);
    }

    @Transactional
    public void removeItem(String userId, Long productId) {
        CartItem item = cartRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Item not found in cart for productId: " + productId));
        cartRepository.delete(item);
    }

    @Transactional
    public void clearCart(String userId) {
        cartRepository.deleteByUserId(userId);
    }
}
