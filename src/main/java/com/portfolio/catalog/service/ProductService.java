package com.portfolio.catalog.service;

import com.portfolio.catalog.dto.CreateProductRequest;
import com.portfolio.catalog.dto.PagedProductResponse;
import com.portfolio.catalog.dto.ProductResponse;
import com.portfolio.catalog.dto.UpdateProductRequest;
import com.portfolio.catalog.exception.DuplicateSkuException;
import com.portfolio.catalog.exception.InvalidRequestException;
import com.portfolio.catalog.exception.ResourceNotFoundException;
import com.portfolio.catalog.model.Product;
import com.portfolio.catalog.repository.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.Set;

@Service
public class ProductService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "name", "priceCents", "createdAt");
    private static final int MAX_PAGE_NUMBER = 10_000;

    private final ProductRepository productRepository;
    private final Clock clock;

    public ProductService(ProductRepository productRepository, Clock clock) {
        this.productRepository = productRepository;
        this.clock = clock;
    }

    public ProductResponse create(CreateProductRequest request) {
        validateIsoCurrency(request.currency());
        Instant now = Instant.now(clock);
        try {
            Product saved = productRepository.saveAndFlush(new Product(
                    request.sku(),
                    request.name(),
                    request.category(),
                    request.priceCents(),
                    request.currency(),
                    now));
            return ProductResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateSkuException("Product SKU already exists: " + request.sku());
        }
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        if (id == null || id < 1) {
            throw new InvalidRequestException("Product ID must be a positive integer");
        }
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        return ProductResponse.from(product);
    }

    @Transactional(readOnly = true)
    public PagedProductResponse list(String category, int page, int size, String sortBy) {
        if (page < 0 || page > MAX_PAGE_NUMBER) {
            throw new InvalidRequestException("Parameter 'page' must be between 0 and " + MAX_PAGE_NUMBER);
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("Parameter 'size' must be between 1 and 100");
        }
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new InvalidRequestException("Invalid sortBy field: " + sortBy);
        }

        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, sortBy));
        Page<Product> result = (category == null || category.isBlank())
                ? productRepository.findAll(pageable)
                : productRepository.findByCategoryIgnoreCase(category.trim(), pageable);
        return PagedProductResponse.from(result.map(ProductResponse::from));
    }

    @Transactional
    public ProductResponse update(Long id, UpdateProductRequest request) {
        if (id == null || id < 1) {
            throw new InvalidRequestException("Product ID must be a positive integer");
        }
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        product.update(request.name(), request.category(), request.priceCents(), request.active(), Instant.now(clock));
        return ProductResponse.from(productRepository.save(product));
    }

    @Transactional
    public void delete(Long id) {
        if (id == null || id < 1) {
            throw new InvalidRequestException("Product ID must be a positive integer");
        }
        int deleted = productRepository.deleteByIdReturningCount(id);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Product not found: " + id);
        }
    }

    private void validateIsoCurrency(String currency) {
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Unsupported ISO-4217 currency code: " + currency);
        }
    }
}
