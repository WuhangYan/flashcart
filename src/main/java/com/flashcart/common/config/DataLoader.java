package com.flashcart.common.config;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.flashcart.catalog.Product;
import com.flashcart.catalog.ProductRepository;

import com.flashcart.order.Inventory;
import com.flashcart.order.InventoryRepository;
import java.math.BigDecimal;

@Configuration
public class DataLoader {

    @Bean
    CommandLineRunner initMongoDB(ProductRepository productRepository) {
        return args -> {
            if (productRepository.count() > 0) {
                return; // Skip if data already exists
            }

            List<Product> products = new ArrayList<>();
            Instant now = Instant.now();

            for (int i = 1; i <= 50; i++) {
                Product.ProductVariant variant = Product.ProductVariant.builder()
                        .sku("SKU-" + i)
                        .color("Black")
                        .size("M")
                        .price(99.99 + i)
                        .stock(100)
                        .build();

                Product product = Product.builder()
                        .name("Flash Shoe " + i)
                        .description("Limited edition shoe number " + i)
                        .category("Sneakers")
                        // Stagger createdAt to test cursor pagination later
                        .createdAt(now.minus(i, ChronoUnit.MINUTES))
                        .variants(List.of(variant))
                        .build();
                products.add(product);
            }

            productRepository.saveAll(products);
            System.out.println("✅ Seeded " + products.size() + " products into MongoDB.");
        };
    }

    @Bean
    CommandLineRunner initDataBase(InventoryRepository inventoryRepository) {
        return args -> {
            if(inventoryRepository.count() > 0) {
                return;
            }
            if (inventoryRepository.count() == 0) {
                inventoryRepository.save(Inventory.builder().sku("SKU-1").stock(10).version(0L).build());
                inventoryRepository.save(Inventory.builder().sku("SKU-2").stock(5).version(0L).build());
                System.out.println("✅ Seeded inventory data.");
            }
        };
    }
}