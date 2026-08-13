package com.example.app.support;

import com.example.app.order.repository.OrderRepository;
import com.example.app.product.Product;
import com.example.app.product.ProductRepository;
import com.example.app.security.JwtService;
import com.example.app.user.Role;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

/**
 * Base class for integration tests. Boots the full Spring context against a
 * real PostgreSQL instance (Testcontainers) so pessimistic locking and Flyway
 * migrations behave exactly as in production. Requires Docker to be running.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
public abstract class AbstractIntegrationTest {

    /*
     * By default an ephemeral PostgreSQL container is used (portable, works on
     * CI/Linux/macOS). On environments where the in-JVM Docker client cannot
     * reach the daemon (e.g. some Windows Docker Desktop builds), pass
     *   -Dtest.db.url=jdbc:postgresql://localhost:5432/order_api_test
     *   [-Dtest.db.username=postgres -Dtest.db.password=postgres]
     * to run against an existing local PostgreSQL instead.
     */
    private static final String EXTERNAL_DB_URL = System.getProperty("test.db.url");
    private static final boolean USE_EXTERNAL_DB = EXTERNAL_DB_URL != null;

    static final PostgreSQLContainer<?> POSTGRES = USE_EXTERNAL_DB
            ? null : new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        if (!USE_EXTERNAL_DB) {
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        if (USE_EXTERNAL_DB) {
            registry.add("spring.datasource.url", () -> EXTERNAL_DB_URL);
            registry.add("spring.datasource.username",
                    () -> System.getProperty("test.db.username", "postgres"));
            registry.add("spring.datasource.password",
                    () -> System.getProperty("test.db.password", "postgres"));
        } else {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        }
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected ProductRepository productRepository;

    @Autowired
    protected OrderRepository orderRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected JwtService jwtService;

    @BeforeEach
    void cleanDatabase() {
        orderRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
    }

    protected User createUser(String username, Role role) {
        return userRepository.save(new User(username, passwordEncoder.encode("password123"), role));
    }

    protected String bearerFor(User user) {
        return "Bearer " + jwtService.generateToken(user.getUsername(), user.getRole().name());
    }

    protected Product createProduct(String name, String price, int stock, boolean active) {
        return productRepository.save(new Product(name, new BigDecimal(price), stock, active));
    }
}
