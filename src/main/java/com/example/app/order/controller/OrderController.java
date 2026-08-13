package com.example.app.order.controller;

import com.example.app.order.dto.request.CreateOrderRequest;
import com.example.app.order.dto.response.OrderResponse;
import com.example.app.order.service.OrderService;
import com.example.app.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


@Tag(name = "Orders")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @Operation(summary = "Create an order from the request items")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@AuthenticationPrincipal AuthenticatedUser principal,
                                @Valid @RequestBody CreateOrderRequest request) {
        return orderService.createOrder(principal.getId(), request);
    }

    @Operation(summary = "List the current user's orders (newest first, size <= 50)")
    @GetMapping
    public Page<OrderResponse> list(@AuthenticationPrincipal AuthenticatedUser principal,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "10") int size) {
        return orderService.getMyOrders(principal.getId(), page, size);
    }

    @Operation(summary = "Get one of the current user's orders, including items")
    @GetMapping("/{id}")
    public OrderResponse detail(@AuthenticationPrincipal AuthenticatedUser principal,
                                @PathVariable Long id) {
        return orderService.getMyOrderDetail(principal.getId(), id);
    }

    @Operation(summary = "Pay for a pending order (mock payment)")
    @PutMapping("/{id}/pay")
    public OrderResponse pay(@AuthenticationPrincipal AuthenticatedUser principal,
                             @PathVariable Long id) {
        return orderService.payOrder(principal.getId(), id);
    }

    @Operation(summary = "Cancel a pending order and restore stock (refund if paid)")
    @PutMapping("/{id}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal AuthenticatedUser principal,
                                @PathVariable Long id) {
        return orderService.cancelOrder(principal.getId(), id);
    }
}
