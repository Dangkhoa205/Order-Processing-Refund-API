package com.example.app.order.service;

import com.example.app.common.exception.BusinessException;
import com.example.app.common.exception.ErrorCode;
import com.example.app.order.dto.request.CreateOrderRequest;
import com.example.app.order.dto.request.OrderItemRequest;
import com.example.app.order.dto.response.OrderResponse;
import com.example.app.order.entity.Order;
import com.example.app.order.entity.OrderItem;
import com.example.app.order.enums.OrderStatus;
import com.example.app.order.enums.PaymentStatus;
import com.example.app.order.mapper.OrderMapper;
import com.example.app.order.repository.OrderRepository;
import com.example.app.product.Product;
import com.example.app.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
public class OrderService {

    private static final int MAX_PAGE_SIZE = 50;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final OrderCodeGenerator orderCodeGenerator;
    private final OrderMapper orderMapper;

    // create
    @Transactional
    public OrderResponse createOrder(Long userId, CreateOrderRequest request) {


        if (request.items() == null || request.items().isEmpty()) {
            throw new BusinessException(ErrorCode.EMPTY_ORDER_ITEMS);
        }

        Map<Long, Integer> quantityByProductId = new LinkedHashMap<>();
        for (OrderItemRequest item : request.items()) {
            if (item.quantity() == null || item.quantity() <= 0) {
                throw new BusinessException(ErrorCode.INVALID_QUANTITY,
                        "Quantity must be greater than zero for product " + item.productId());
            }
            if (quantityByProductId.putIfAbsent(item.productId(), item.quantity()) != null) {
                throw new BusinessException(ErrorCode.DUPLICATE_PRODUCT,
                        "Product " + item.productId() + " appears more than once");
            }
        }

        List<Long> sortedProductIds = quantityByProductId.keySet().stream().sorted().toList();

        Map<Long, Product> productById = productRepository.findAllByIdForUpdate(sortedProductIds)
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));

        for (Long productId : sortedProductIds) {
            Product product = productById.get(productId);
            if (product == null) {
                throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND,
                        "Product " + productId + " does not exist");
            }
            if (!product.isActive()) {
                throw new BusinessException(ErrorCode.PRODUCT_NOT_ACTIVE,
                        "Product " + productId + " is not active");
            }
            int requested = quantityByProductId.get(productId);
            if (product.getStock() < requested) {
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                        "Product " + productId + " has only " + product.getStock()
                                + " items remaining");
            }
        }

        Order order = new Order();
        order.setOrderCode(orderCodeGenerator.generate());
        order.setUserId(userId);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.UNPAID);
        order.setShippingAddress(request.shippingAddress());
        order.setNote(request.note());

        BigDecimal total = BigDecimal.ZERO;
        for (Long productId : sortedProductIds) {
            Product product = productById.get(productId);
            int quantity = quantityByProductId.get(productId);

            product.setStock(product.getStock() - quantity);
            BigDecimal unitPrice = product.getPrice();
            BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity));

            OrderItem orderItem = new OrderItem();
            orderItem.setProductId(productId);
            orderItem.setProductName(product.getName());
            orderItem.setQuantity(quantity);
            orderItem.setUnitPrice(unitPrice);
            orderItem.setSubtotal(subtotal);
            order.addItem(orderItem);

            total = total.add(subtotal);
        }
        order.setTotalAmount(total);


        return orderMapper.toResponse(orderRepository.save(order));
    }

   // read
    @Transactional(readOnly = true)
    public Page<OrderResponse> getMyOrders(Long userId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        Pageable pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return orderRepository.findByUserId(userId, pageable).map(orderMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public OrderResponse getMyOrderDetail(Long userId, Long orderId) {
        Order order = orderRepository.findDetailByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
        return orderMapper.toResponse(order);
    }

    // payy
    @Transactional
    public OrderResponse payOrder(Long userId, Long orderId) {
        Order order = orderRepository.findDetailByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));

        // Check PAID first so repeated payment returns PAYMENT_ALREADY_COMPLETED.
        if (order.getPaymentStatus() != PaymentStatus.UNPAID) {
            throw new BusinessException(ErrorCode.PAYMENT_ALREADY_COMPLETED);
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BusinessException(ErrorCode.ORDER_CANNOT_BE_PAID,
                    "Order " + orderId + " cannot be paid in status " + order.getStatus());
        }

        order.setPaymentStatus(PaymentStatus.PAID);   // mock payment; no external gateway
        return orderMapper.toResponse(order);
    }

    // cancel
    @Transactional
    public OrderResponse cancelOrder(Long userId, Long orderId) {
        Order order = orderRepository.findDetailByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));

        // Only PENDING orders can be cancelled by a user. A cancelled order is no longer
        // PENDING, so this guard also blocks repeated cancellation (and double restore).
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BusinessException(ErrorCode.ORDER_CANNOT_BE_CANCELLED,
                    "Order " + orderId + " cannot be cancelled in status " + order.getStatus());
        }

        cancelInternal(order);
        return orderMapper.toResponse(order);
    }

    // update status
    @Transactional
    public OrderResponse updateStatusByAdmin(Long orderId, OrderStatus targetStatus) {
        Order order = orderRepository.findDetailById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));

        if (order.getStatus().isFinal()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Order in status " + order.getStatus() + " cannot be updated");
        }
        if (!order.getStatus().canTransitionTo(targetStatus)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot change status from " + order.getStatus() + " to " + targetStatus);
        }

        if (targetStatus == OrderStatus.CANCELLED) {
            cancelInternal(order);   // restore stock + refund if paid
        } else {
            order.setStatus(targetStatus);
        }
        return orderMapper.toResponse(order);
    }

    //hehe
    private void cancelInternal(Order order) {
        Map<Long, Integer> quantityByProductId = order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getProductId, OrderItem::getQuantity, Integer::sum));

        List<Long> sortedProductIds = quantityByProductId.keySet().stream().sorted().toList();

        List<Product> products = productRepository.findAllByIdForUpdate(sortedProductIds);
        for (Product product : products) {
            product.setStock(product.getStock() + quantityByProductId.get(product.getId()));
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(java.time.LocalDateTime.now());

        if (order.getPaymentStatus() == PaymentStatus.PAID) {
            order.setPaymentStatus(PaymentStatus.REFUNDED);
            order.setRefundedAt(java.time.LocalDateTime.now());
        }
    }
}
