package com.flashcart.order;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;

import com.flashcart.common.error.ConflictException;

@SpringBootTest
class OrderConcurrencyTest {

    @Autowired
    OrderService orderService;

    @Autowired
    InventoryRepository inventoryRepository;

    @Test
    void concurrentOrdersShouldNotOversell() throws Exception {
        // Arrange: reset stock to 10 before the race
        Inventory inv = inventoryRepository.findBySku("SKU-1").orElseThrow();
        inv.setStock(10);
        inventoryRepository.saveAndFlush(inv);

        int threads = 15;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final String userId = "user-" + i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(); // all threads start together
                try {
                    orderService.createOrder(new OrderService.CreateOrderRequest(
                            userId,
                            List.of(new OrderService.OrderItemRequest("SKU-1", 1, BigDecimal.TEN))
                    ));
                    return "SUCCESS";
                } catch (ConflictException e) {
                    return "BUSINESS_CONFLICT";
                } catch (OptimisticLockingFailureException e) {
                    return "OPTIMISTIC_LOCK";
                } catch (Exception e) {
                    return "OTHER:" + e.getClass().getSimpleName() + ":" + e.getMessage();
                }
            }));
        }

        ready.await();
        start.countDown();

        int success = 0, business = 0, optimistic = 0, other = 0;
        for (Future<String> f : futures) {
            String r = f.get(15, TimeUnit.SECONDS);
            switch (r) {
                case "SUCCESS" -> success++;
                case "BUSINESS_CONFLICT" -> business++;
                case "OPTIMISTIC_LOCK" -> optimistic++;
                default -> { other++; System.out.println("UNEXPECTED -> " + r); }
            }
        }
        pool.shutdown();

        Inventory after = inventoryRepository.findBySku("SKU-1").orElseThrow();
        System.out.printf("success=%d business=%d optimistic=%d other=%d stockAfter=%d%n",
                success, business, optimistic, other, after.getStock());

        assertTrue(after.getStock() >= 0, "Stock must never go negative");
        assertEquals(10, success + after.getStock(),
                "Conservation check: success + remaining stock == initial 10");
        assertEquals(0, other, "No unexpected exceptions");
    }
}