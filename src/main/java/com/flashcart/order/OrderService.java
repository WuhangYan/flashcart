package com.flashcart.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.flashcart.common.error.ConflictException;
import com.flashcart.common.error.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final InventoryRepository inventoryRepository;
    private final AuditLogService auditLogService;
    private final JsonMapper.Builder builder;

    public record OrderItemRequest(String sku, Integer quantity, BigDecimal price) {}
    public record CreateOrderRequest(String userId, List<OrderItemRequest> items) {}

    @Transactional
    public Order createOrder(CreateOrderRequest req) {
        Order order = Order.builder()
                .userId((req.userId()))
                .status((Order.OrderStatus.PENDING))
                .createdAt(Instant.now())
                .totalAmount(BigDecimal.ZERO)
                .build();
        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;

        for(OrderItemRequest itemReq: req.items()) {
            // Fetch inventory with Optimistic Lock (Hibernate handles version check on update)
            Inventory inv = inventoryRepository.findBySku(itemReq.sku())
                    .orElseThrow(() -> new ResourceNotFoundException("SKU not found: " + itemReq.sku()));
            // Check stock
            if(inv.getStock() < itemReq.quantity()) {
                throw new ConflictException("Out of stock for SKU: " + itemReq.sku());
            }
            // Deduct stock
            inv.setStock(inv.getStock() - itemReq.quantity());
            inventoryRepository.save(inv);
            // Build order
            OrderItem oItem = OrderItem.builder()
                    .order(order)
                    .sku(itemReq.sku())
                    .quantity(itemReq.quantity())
                    .price(itemReq.price())
                    .build();

            orderItems.add(oItem);
            totalAmount = totalAmount.add(itemReq.price().multiply(BigDecimal.valueOf(itemReq.quantity())));
        }
        order.setItems((orderItems));
        order.setTotalAmount(totalAmount);

        Order savedOrder = orderRepository.save(order);
        // Write audit log using REQUIRES_NEW (will save even if outer transaction rolls back)
        try {
            auditLogService.logOrderCreation(savedOrder.getId(), req.userId());
        } catch (Exception e) {
            log.error("Failed to write audit log, but order was successful", e);
        }
        return savedOrder;
    }

    @Transactional(readOnly = true)
    public List<Order> getUserOrders(String userId) {
        return orderRepository.findAllByUserId(userId);
    }
}
