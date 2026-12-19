package com.flashcart.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flashcart.common.error.ConflictException;
import com.flashcart.common.error.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderTransactionalService {

    private final OrderRepository orderRepository;
    private final InventoryRepository inventoryRepository;

    @Transactional
    public Order createOrderTransactional(OrderService.CreateOrderRequest request) {
        Order order = Order.builder()
                .userId(request.userId())
                .status(Order.OrderStatus.PENDING)
                .createdAt(Instant.now())
                .totalAmount(BigDecimal.ZERO)
                .build();

        List<OrderItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (OrderService.OrderItemRequest item : request.items()) {
            Inventory inv = inventoryRepository.findBySku(item.sku())
                    .orElseThrow(() -> new ResourceNotFoundException("SKU not found: " + item.sku()));
            if (inv.getStock() < item.quantity()) {
                throw new ConflictException("Out of stock for SKU: " + item.sku());
            }
            inv.setStock(inv.getStock() - item.quantity());
            inventoryRepository.save(inv);

            items.add(OrderItem.builder()
                    .order(order)
                    .sku(item.sku())
                    .quantity(item.quantity())
                    .price(item.price())
                    .build());
            total = total.add(item.price().multiply(BigDecimal.valueOf(item.quantity())));
        }

        order.setItems(items);
        order.setTotalAmount(total);
        return orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public List<Order> getUserOrders(String userId) {
        return orderRepository.findAllByUserId(userId);
    }
}