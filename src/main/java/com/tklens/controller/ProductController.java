package com.tklens.controller;

import com.tklens.domain.Finish;
import com.tklens.domain.ProductCategory;
import com.tklens.dto.ProductDto;
import com.tklens.service.ProductService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /**
     * Catalog listing with optional filters:
     * {@code ?category=PAINT&finish=MATTE&q=teal}
     */
    @GetMapping
    public List<ProductDto> list(@RequestParam(required = false) ProductCategory category,
                                 @RequestParam(required = false) Finish finish,
                                 @RequestParam(required = false, name = "q") String search) {
        return productService.list(category, finish, search);
    }

    @GetMapping("/{id}")
    public ProductDto get(@PathVariable Long id) {
        return productService.getById(id);
    }
}