package com.example.app;

import com.example.app.product.Product;
import com.example.app.support.AbstractIntegrationTest;
import com.example.app.user.Role;
import com.example.app.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


class ProductApiIntegrationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("List products returns all products for an authenticated user")
    void listProducts() throws Exception {
        User user = createUser("alice", Role.USER);
        createProduct("Keyboard", "500000.00", 10, true);
        createProduct("Mouse", "250000.00", 20, true);

        mockMvc.perform(get("/api/v1/products").header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    @DisplayName("List products can filter by active=true")
    void listActiveProducts() throws Exception {
        User user = createUser("alice", Role.USER);
        createProduct("Active", "100000.00", 5, true);
        createProduct("Inactive", "100000.00", 5, false);

        mockMvc.perform(get("/api/v1/products?active=true").header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Active"))
                .andExpect(jsonPath("$.content[0].active").value(true));
    }

    @Test
    @DisplayName("Get product by id returns the product")
    void getProductById() throws Exception {
        User user = createUser("alice", Role.USER);
        Product product = createProduct("Keyboard", "500000.00", 10, true);

        mockMvc.perform(get("/api/v1/products/{id}", product.getId())
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(product.getId()))
                .andExpect(jsonPath("$.name").value("Keyboard"))
                .andExpect(jsonPath("$.price").value(500000.00))
                .andExpect(jsonPath("$.stock").value(10));
    }

    @Test
    @DisplayName("Get a missing product returns 404 PRODUCT_NOT_FOUND")
    void getMissingProduct() throws Exception {
        User user = createUser("alice", Role.USER);

        mockMvc.perform(get("/api/v1/products/{id}", 999999L)
                        .header(AUTHORIZATION, bearerFor(user)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    @DisplayName("Listing products requires authentication")
    void listRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isUnauthorized());
    }
}
