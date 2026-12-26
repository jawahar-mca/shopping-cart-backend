package com.shoppingcart.product.service;

import com.shoppingcart.product.model.Product;
import com.shoppingcart.product.repository.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public List<Product> findAll(String category) {
        if (category != null && !category.isBlank()) {
            return productRepository.findByCategoryIgnoreCase(category);
        }
        return productRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Product findById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found: " + id));
    }

    @Transactional
    public Product create(Product product) {
        productRepository.findBySku(product.getSku()).ifPresent(existing -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Product SKU already exists: " + product.getSku());
        });
        product.setId(null);
        return productRepository.save(product);
    }

    @Transactional
    public Product update(Long id, Product updated) {
        Product existing = findById(id);
        if (!existing.getSku().equalsIgnoreCase(updated.getSku())) {
            productRepository.findBySku(updated.getSku()).ifPresent(conflict -> {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Product SKU already exists: " + updated.getSku());
            });
        }
        existing.setSku(updated.getSku());
        existing.setName(updated.getName());
        existing.setDescription(updated.getDescription());
        existing.setCategory(updated.getCategory());
        existing.setPrice(updated.getPrice());
        existing.setImageUrl(updated.getImageUrl());
        return productRepository.save(existing);
    }

    @Transactional
    public void delete(Long id) {
        Product existing = findById(id);
        productRepository.delete(existing);
    }
}
