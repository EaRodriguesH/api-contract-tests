package com.portfolio.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record CreateProductRequest(
        @NotBlank(message = "SKU is required")
        @Size(min = 3, max = 40, message = "SKU must be between 3 and 40 characters")
        String sku,

        @NotBlank(message = "Name is required")
        @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
        String name,

        @NotBlank(message = "Category is required")
        @Size(min = 2, max = 60, message = "Category must be between 2 and 60 characters")
        String category,

        @NotNull(message = "Price in cents is required")
        @Min(value = 1, message = "Price must be at least 1 cent")
        @Max(value = 100_000_000_000L, message = "Price exceeds maximum allowed limit")
        Long priceCents,

        @NotBlank(message = "Currency is required")
        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO-4217 code")
        String currency
) {
    public CreateProductRequest {
        sku = sku == null ? null : sku.trim().toUpperCase(Locale.ROOT);
        name = name == null ? null : name.trim();
        category = category == null ? null : category.trim();
        currency = currency == null ? null : currency.trim().toUpperCase(Locale.ROOT);
    }
}
