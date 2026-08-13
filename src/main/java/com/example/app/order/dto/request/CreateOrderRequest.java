package com.example.app.order.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateOrderRequest(
        @NotBlank(message = "shippingAddress is required")
        @Size(max = 500, message = "shippingAddress must be at most 500 characters")
        String shippingAddress,

        @Size(max = 500, message = "note must be at most 500 characters")
        String note,

        // Presence is required here; an empty list is rejected in the service with
        // the dedicated EMPTY_ORDER_ITEMS business code.
        @NotNull(message = "items is required")
        @Valid
        List<OrderItemRequest> items
) {
}
