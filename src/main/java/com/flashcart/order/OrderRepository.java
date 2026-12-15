package com.flashcart.order;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    // This resolves the N+1 problem by doing a JOIN FETCH under the hood
    @EntityGraph(attributePaths = {"items"})
    List<Order> findAllByUserId(String userId);

    @EntityGraph(attributePaths = {"items"})
    Optional<Order> findWithItemsById(Long id);
}