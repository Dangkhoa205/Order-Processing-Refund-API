package com.example.app;

import com.example.app.order.entity.Order;
import com.example.app.order.enums.OrderStatus;
import com.example.app.order.enums.PaymentStatus;
import com.example.app.product.Product;
import com.example.app.support.AbstractIntegrationTest;
import com.example.app.user.Role;
import com.example.app.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers the mandatory automated test cases from the assessment specification.
 */
class OrderApiIntegrationTest extends AbstractIntegrationTest {

    private String orderJson(String shippingAddress, List<Map<String, Object>> items) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "shippingAddress", shippingAddress,
                "note", "Call before delivery",
                "items", items));
    }

    private Map<String, Object> item(Long productId, int quantity) {
        return Map.of("productId", productId, "quantity", quantity);
    }

    // 1 -------------------------------------------------------------------
    @Test
    @DisplayName("1. Create an order successfully and verify stock is reduced")
    void createOrderReducesStock() throws Exception {
        User user = createUser("alice", Role.USER);
        Product keyboard = createProduct("Mechanical Keyboard", "500000.00", 10, true);
        Product mouse = createProduct("Wireless Mouse", "250000.00", 10, true);

        String body = orderJson("123 Nguyen Tat Thanh",
                List.of(item(keyboard.getId(), 2), item(mouse.getId(), 1)));

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.totalAmount").value(1250000.00))
                .andExpect(jsonPath("$.items.length()").value(2));

        assertThat(productRepository.findById(keyboard.getId()).orElseThrow().getStock()).isEqualTo(8);
        assertThat(productRepository.findById(mouse.getId()).orElseThrow().getStock()).isEqualTo(9);
    }

    // 2 -------------------------------------------------------------------
    @Test
    @DisplayName("2. Reject an empty item list")
    void rejectEmptyItemList() throws Exception {
        User user = createUser("alice", Role.USER);
        String body = orderJson("123 Nguyen Tat Thanh", List.of());

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_ORDER_ITEMS"));
    }

    // 3 -------------------------------------------------------------------
    @Test
    @DisplayName("3. Reject duplicate product IDs")
    void rejectDuplicateProductIds() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);

        String body = orderJson("123 Nguyen Tat Thanh",
                List.of(item(product.getId(), 1), item(product.getId(), 2)));

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PRODUCT"));
    }

    // 4 -------------------------------------------------------------------
    @Test
    @DisplayName("4a. Reject a missing product")
    void rejectMissingProduct() throws Exception {
        User user = createUser("alice", Role.USER);
        String body = orderJson("123 Nguyen Tat Thanh", List.of(item(999999L, 1)));

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    @DisplayName("4b. Reject an inactive product")
    void rejectInactiveProduct() throws Exception {
        User user = createUser("alice", Role.USER);
        Product inactive = createProduct("Discontinued Webcam", "400000.00", 10, false);

        String body = orderJson("123 Nguyen Tat Thanh", List.of(item(inactive.getId(), 1)));

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_ACTIVE"));
    }

    // 5 -------------------------------------------------------------------
    @Test
    @DisplayName("5. Reject insufficient stock")
    void rejectInsufficientStock() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Limited Item", "100000.00", 2, true);

        String body = orderJson("123 Nguyen Tat Thanh", List.of(item(product.getId(), 3)));

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStock()).isEqualTo(2);
    }

    // 6 -------------------------------------------------------------------
    @Test
    @DisplayName("6. Roll back all stock changes when one order item fails")
    void rollbackAllWhenOneItemFails() throws Exception {
        User user = createUser("alice", Role.USER);
        Product ok = createProduct("In Stock", "100000.00", 10, true);
        Product low = createProduct("Almost Out", "100000.00", 1, true);

        String body = orderJson("123 Nguyen Tat Thanh",
                List.of(item(ok.getId(), 2), item(low.getId(), 5)));

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        // Neither product's stock changed, and no order was persisted.
        assertThat(productRepository.findById(ok.getId()).orElseThrow().getStock()).isEqualTo(10);
        assertThat(productRepository.findById(low.getId()).orElseThrow().getStock()).isEqualTo(1);
        assertThat(orderRepository.count()).isZero();
    }

    // 7 -------------------------------------------------------------------
    @Test
    @DisplayName("7. Use the product price from the database")
    void useDatabasePrice() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);

        // Client attempts to smuggle a fake price/name; they must be ignored.
        String body = objectMapper.writeValueAsString(Map.of(
                "shippingAddress", "123 Nguyen Tat Thanh",
                "items", List.of(Map.of(
                        "productId", product.getId(),
                        "quantity", 2,
                        "unitPrice", 1,
                        "productName", "HACKED"))));

        mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(1000000.00))
                .andExpect(jsonPath("$.items[0].unitPrice").value(500000.00))
                .andExpect(jsonPath("$.items[0].productName").value("Mechanical Keyboard"));
    }

    // 8 -------------------------------------------------------------------
    @Test
    @DisplayName("8. Reject access to another user's order (404, not ownership details)")
    void rejectAccessToOtherUsersOrder() throws Exception {
        User alice = createUser("alice", Role.USER);
        User bob = createUser("bob", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);

        String body = orderJson("123 Nguyen Tat Thanh", List.of(item(product.getId(), 1)));
        String response = mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long orderId = objectMapper.readTree(response).get("id").asLong();

        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header(AUTHORIZATION, bearerFor(bob)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    // 9 -------------------------------------------------------------------
    @Test
    @DisplayName("9. Cancel a pending unpaid order and restore stock")
    void cancelUnpaidOrderRestoresStock() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);
        long orderId = placeOrder(user, product.getId(), 3);

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStock()).isEqualTo(7);

        mockMvc.perform(put("/api/v1/orders/{id}/cancel", orderId)
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStock()).isEqualTo(10);
    }

    // 10 ------------------------------------------------------------------
    @Test
    @DisplayName("10. Cancel a paid order, restore stock, and set payment status to REFUNDED")
    void cancelPaidOrderRefunds() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);
        long orderId = placeOrder(user, product.getId(), 3);

        mockMvc.perform(put("/api/v1/orders/{id}/pay", orderId)
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        mockMvc.perform(put("/api/v1/orders/{id}/cancel", orderId)
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStock()).isEqualTo(10);
        Order reloaded = orderRepository.findById(orderId).orElseThrow();
        assertThat(reloaded.getRefundedAt()).isNotNull();
    }

    // 11 ------------------------------------------------------------------
    @Test
    @DisplayName("11. Reject repeated cancellation without restoring stock again")
    void rejectRepeatedCancellation() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);
        long orderId = placeOrder(user, product.getId(), 3);

        mockMvc.perform(put("/api/v1/orders/{id}/cancel", orderId)
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk());
        assertThat(productRepository.findById(product.getId()).orElseThrow().getStock()).isEqualTo(10);

        mockMvc.perform(put("/api/v1/orders/{id}/cancel", orderId)
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_CANNOT_BE_CANCELLED"));

        // Stock must not be restored a second time.
        assertThat(productRepository.findById(product.getId()).orElseThrow().getStock()).isEqualTo(10);
    }

    // 12 ------------------------------------------------------------------
    @Test
    @DisplayName("12. Reject an invalid order status transition (admin)")
    void rejectInvalidStatusTransition() throws Exception {
        User admin = createUser("root", Role.ADMIN);
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);
        long orderId = placeOrder(user, product.getId(), 1);

        // PENDING -> PROCESSING skips CONFIRMED and is invalid.
        String body = objectMapper.writeValueAsString(Map.of("status", "PROCESSING"));
        mockMvc.perform(put("/api/v1/admin/orders/{id}/status", orderId)
                        .header(AUTHORIZATION, bearerFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    @DisplayName("12b. Admin performs a valid transition PENDING -> CONFIRMED")
    void adminValidTransition() throws Exception {
        User admin = createUser("root", Role.ADMIN);
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);
        long orderId = placeOrder(user, product.getId(), 1);

        String body = objectMapper.writeValueAsString(Map.of("status", "CONFIRMED"));
        mockMvc.perform(put("/api/v1/admin/orders/{id}/status", orderId)
                        .header(AUTHORIZATION, bearerFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    // 13 ------------------------------------------------------------------
    @Test
    @DisplayName("13. Reject USER access to Admin APIs (403)")
    void rejectUserAccessToAdminApi() throws Exception {
        User admin = createUser("root", Role.ADMIN);
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Mechanical Keyboard", "500000.00", 10, true);
        long orderId = placeOrder(user, product.getId(), 1);

        String body = objectMapper.writeValueAsString(Map.of("status", "CONFIRMED"));
        mockMvc.perform(put("/api/v1/admin/orders/{id}/status", orderId)
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    // --- helpers ---------------------------------------------------------

    /**
     * Place an order via the API and return its id.
     */
    private long placeOrder(User user, Long productId, int quantity) throws Exception {
        String body = orderJson("123 Nguyen Tat Thanh", List.of(item(productId, quantity)));
        String response = mockMvc.perform(post("/api/v1/orders")
                        .header(AUTHORIZATION, bearerFor(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }
}
