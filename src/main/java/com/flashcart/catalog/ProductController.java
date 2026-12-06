package com.flashcart.catalog;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.flashcart.common.error.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/v1/products")
@RequiredArgsConstructor
public class ProductController {
    private final ProductService productService;

    @GetMapping
    public PageResponse<Product> getProducts(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "10") int pageSize
    ) {
        return productService.getProducts(cursor, pageSize);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getProductById(
            @PathVariable String id
    ) {
        Product product = productService.getProductById((id));
        if(product == null) throw new ResourceNotFoundException("Product not found with id: " + id);
        return ResponseEntity.ok(product);
    }
}
