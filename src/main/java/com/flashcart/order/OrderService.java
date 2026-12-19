package com.flashcart.order;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderTransactionalService txService;
    private final DistributedLockService lockService;
    private final AuditLogService auditLogService;

    public record OrderItemRequest(String sku, Integer quantity, BigDecimal price) {}
    public record CreateOrderRequest(String userId, List<OrderItemRequest> items) {}

    public Order createOrder(CreateOrderRequest request) {
        // Sort by SKU to prevent deadlocks when two requests touch overlapping SKUs in opposite order
        List<OrderItemRequest> sorted = request.items().stream()
                .sorted(Comparator.comparing(OrderItemRequest::sku))
                .toList();

        List<DistributedLockService.LockHandle> handles = new ArrayList<>();
        try {
            for (OrderItemRequest item : sorted) {
                handles.add(lockService.acquire(
                        "lock:inventory:" + item.sku(), Duration.ofSeconds(3)));
            }

            Order saved = txService.createOrderTransactional(request);

            // Audit runs AFTER commit, in its own transaction
            try {
                auditLogService.logOrderCreation(saved.getId(), request.userId());
            } catch (Exception e) {
                log.error("Audit log failed", e);
            }
            return saved;
        } finally {
            // Release in reverse order
            for (int i = handles.size() - 1; i >= 0; i--) {
                lockService.release(handles.get(i));
            }
        }
    }

    @Transactional(readOnly = true)
    public List<Order> getUserOrders(String userId) {
        return txService.getUserOrders(userId);   // add a method to txService if needed
    }
}