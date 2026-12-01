package com.portfolio.catalog.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record PagedProductResponse(
        List<ProductResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static PagedProductResponse from(Page<ProductResponse> pageData) {
        return new PagedProductResponse(
                pageData.getContent(),
                pageData.getNumber(),
                pageData.getSize(),
                pageData.getTotalElements(),
                pageData.getTotalPages()
        );
    }
}
