package com.flashcart.catalog;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = "reviews")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
// ESR Principle: Equality (productId), Sort (createdAt DESC)
@CompoundIndexes({
        @CompoundIndex(name = "idx_product_created", def = "{'productId': 1, 'createdAt': -1}")
})
public class Review {
    @Id
    private String id;
    private String productId;
    private String userId;
    private int rating;
    private String content;
    private Instant createdAt;
}