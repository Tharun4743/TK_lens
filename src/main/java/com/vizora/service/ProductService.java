package com.vizora.service;

import com.vizora.domain.Finish;
import com.vizora.domain.Product;
import com.vizora.domain.ProductCategory;
import com.vizora.dto.ProductDto;
import com.vizora.repository.ProductRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /**
     * Catalog listing with optional category / finish / free-text search filters.
     */
    public List<ProductDto> list(ProductCategory category, Finish finish, String search) {
        String q = search == null ? "" : search.trim().toLowerCase();
        return productRepository.findAll().stream()
                .filter(p -> category == null || p.getCategory() == category)
                .filter(p -> finish == null || p.getFinish() == finish)
                .filter(p -> q.isEmpty()
                        || p.getName().toLowerCase().contains(q)
                        || p.getColorName().toLowerCase().contains(q)
                        || (p.getDescription() != null && p.getDescription().toLowerCase().contains(q)))
                .sorted(Comparator.comparing(Product::getCategory)
                        .thenComparing(Product::getName))
                .map(ProductDto::from)
                .toList();
    }

    public ProductDto getById(Long id) {
        return ProductDto.from(getEntity(id));
    }

    public Product getEntity(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found: " + id));
    }
}