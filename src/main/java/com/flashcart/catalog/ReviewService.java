package com.flashcart.catalog;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;

    public Review addReview(String productId, Review review) {
        review.setProductId(productId);
        review.setCreatedAt(Instant.now());
        return reviewRepository.save(review);
    }

    public Page<Review> getReviews(String productId, int page, int size) {
        // Note: Offset pagination is acceptable here for demonstration, but C-side infinite scroll should use cursor.
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return reviewRepository.findByProductIdOrderByCreatedAtDesc(productId, pageRequest);
    }
}