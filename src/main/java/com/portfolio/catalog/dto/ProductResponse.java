package com.portfolio.catalog.dto;

import com.portfolio.catalog.model.Product;

import java.time.Instant;

public record ProductResponse(
        Long id,
        String sku,
        String name,
        String category,
        long priceCents,
        String currency,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProductResponse from(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getCategory(),
                product.getPriceCents(),
                product.getCurrency(),
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
