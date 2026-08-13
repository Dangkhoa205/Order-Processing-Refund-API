package com.example.app;

import com.example.app.order.service.OrderService;
import com.example.app.order.dto.request.CreateOrderRequest;
import com.example.app.order.dto.request.OrderItemRequest;
import com.example.app.product.Product;
import com.example.app.support.AbstractIntegrationTest;
import com.example.app.user.Role;
import com.example.app.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bonus concurrency test: pessimistic locking must prevent overselling.
 * Requires Docker (real PostgreSQL row locking).
 */
class OrderConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Test
    @DisplayName("Bonus: 10 concurrent orders for 1 unit against stock 5 -> at most 5 succeed, stock never negative")
    void concurrentOrdersNeverOversell() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Limited Edition", "100000.00", 5, true);

        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(threads);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failure = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    startGate.await();
                    CreateOrderRequest request = new CreateOrderRequest(
                            "123 Nguyen Tat Thanh", null,
                            List.of(new OrderItemRequest(product.getId(), 1)));
                    orderService.createOrder(user.getId(), request);
                    success.incrementAndGet();
                } catch (Exception ex) {
                    // Expected once stock is exhausted (INSUFFICIENT_STOCK) or on lock contention.
                    failure.incrementAndGet();
                } finally {
                    doneGate.countDown();
                }
            });
        }

        startGate.countDown();
        assertThat(doneGate.await(30, TimeUnit.SECONDS)).isTrue();
        executor.shutdownNow();

        int remaining = productRepository.findById(product.getId()).orElseThrow().getStock();

        assertThat(success.get()).isEqualTo(5);
        assertThat(failure.get()).isEqualTo(5);
        assertThat(remaining).isZero();
        assertThat(remaining).isGreaterThanOrEqualTo(0);
        assertThat(orderRepository.count()).isEqualTo(5);
    }
}
