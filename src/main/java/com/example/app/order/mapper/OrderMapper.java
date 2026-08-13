package com.example.app.order.mapper;

import com.example.app.order.dto.response.OrderItemResponse;
import com.example.app.order.dto.response.OrderResponse;
import com.example.app.order.entity.Order;
import com.example.app.order.entity.OrderItem;
import org.springframework.stereotype.Component;


@Component
public class OrderMapper {

    public OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderCode(),
                order.getStatus(),
                order.getPaymentStatus(),
                order.getTotalAmount(),
                order.getShippingAddress(),
                order.getNote(),
                order.getItems().stream().map(this::toItemResponse).toList(),
                order.getCreatedAt()
        );
    }

    private OrderItemResponse toItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.getProductId(),
                item.getProductName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getSubtotal()
        );
    }
}
