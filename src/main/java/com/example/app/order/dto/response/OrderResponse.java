package com.example.app.order.dto.response;

import com.example.app.order.enums.OrderStatus;
import com.example.app.order.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;


public record OrderResponse(
        Long id,
        String orderCode,
        OrderStatus status,
        PaymentStatus paymentStatus,
        BigDecimal totalAmount,
        String shippingAddress,
        String note,
        List<OrderItemResponse> items,
        LocalDateTime createdAt
) {
}
