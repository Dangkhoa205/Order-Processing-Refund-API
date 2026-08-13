package com.example.app.product;

import com.example.app.product.dto.CreateProductRequest;
import com.example.app.product.dto.ProductResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        boolean active = request.active() == null || request.active();
        BigDecimal price = request.price().setScale(2, RoundingMode.HALF_UP);
        Product product = new Product(request.name(), price, request.stock(), active);
        return ProductResponse.from(productRepository.save(product));
    }
}
