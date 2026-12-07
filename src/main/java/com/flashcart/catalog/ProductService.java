package com.flashcart.catalog;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final MongoTemplate mongoTemplate;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    private static final String CACHE_KEY_PREFIX = "product:";
    private static final long CACHE_TTL_MINUTES = 30;

    /**
     * Cursor-based Pagination using MongoTemplate
     */
    public PageResponse<Product> getProducts(String cursor, int size) {
        Query query = new Query();

        // If cursor is provided, fetch items created BEFORE the cursor timestamp
        if (cursor != null && !cursor.isBlank()) {
            Instant cursorTime = Instant.parse(cursor);
            query.addCriteria(Criteria.where("createdAt").lt(cursorTime));
        }

        // Sort by createdAt DESC, limit by size + 1
        query.with(Sort.by(Sort.Direction.DESC, "createdAt"));
        query.limit(size + 1);

        List<Product> products = mongoTemplate.find(query, Product.class);

        // Determine if there is a next page
        boolean hasNext = products.size() > size;
        String nextCursor = null;

        if (hasNext) {
            products = products.subList(0, size); // Remove the extra item
            Product lastItem = products.get(products.size() - 1);
            nextCursor = lastItem.getCreatedAt().toString();
        }

        return PageResponse.<Product>builder()
                .data(products)
                .nextCursor(nextCursor)
                .build();
    }

    /**
     * Get product by ID with Cache-Aside pattern
     */
    @SneakyThrows
    public Product getProductById(String id) {
        String cacheKey = CACHE_KEY_PREFIX + id;

        // 1. Try to get from Redis
        String cachedProduct = redisTemplate.opsForValue().get(cacheKey);
        if (cachedProduct != null) {
            System.out.println("🎯 Cache HIT for product: " + id);
            return objectMapper.readValue(cachedProduct, Product.class);
        }

        // 2. Cache MISS - fetch from MongoDB
        System.out.println("🐢 Cache MISS for product: " + id);
        Optional<Product> productOpt = Optional.ofNullable(mongoTemplate.findById(id, Product.class));

        if (productOpt.isEmpty()) {
            return null;
        }

        Product product = productOpt.get();

        // 3. Write to Redis with TTL (Cache-Aside)
        redisTemplate.opsForValue().set(
                cacheKey,
                objectMapper.writeValueAsString(product),
                CACHE_TTL_MINUTES,
                TimeUnit.MINUTES
        );

        return product;
    }

    /**
     * Update product and INVALIDATE cache
     */
    public Product updateProduct(String id, Product updatedProduct) {
        updatedProduct.setId(id);
        Product saved = mongoTemplate.save(updatedProduct);

        // Crucial: Delete cache on write to prevent dirty data (Cache Invalidation)
        redisTemplate.delete(CACHE_KEY_PREFIX + id);
        return saved;
    }
}