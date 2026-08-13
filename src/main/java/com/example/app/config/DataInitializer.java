package com.example.app.config;

import com.example.app.product.Product;
import com.example.app.product.ProductRepository;
import com.example.app.user.Role;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;


@Slf4j
@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final String DEFAULT_PASSWORD = "password123";

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        seedUser("user", Role.USER);
        seedUser("admin", Role.ADMIN);

        if (productRepository.count() == 0) {
            productRepository.save(new Product("Mechanical Keyboard", new BigDecimal("500000.00"), 20, true));
            productRepository.save(new Product("Wireless Mouse", new BigDecimal("250000.00"), 30, true));
            productRepository.save(new Product("USB-C Hub", new BigDecimal("350000.00"), 15, true));
            productRepository.save(new Product("Discontinued Webcam", new BigDecimal("400000.00"), 5, false));
            log.info("Seeded demo products.");
        }
    }

    private void seedUser(String username, Role role) {
        if (!userRepository.existsByUsername(username)) {
            userRepository.save(new User(username, passwordEncoder.encode(DEFAULT_PASSWORD), role));
            log.info("Seeded {} user '{}' (password: {})", role, username, DEFAULT_PASSWORD);
        }
    }
}
