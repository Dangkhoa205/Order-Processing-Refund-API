package com.example.app.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;


@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Request validation failed"),
    EMPTY_ORDER_ITEMS(HttpStatus.BAD_REQUEST, "Order item list is empty"),
    DUPLICATE_PRODUCT(HttpStatus.BAD_REQUEST, "Product ID appears more than once"),
    INVALID_QUANTITY(HttpStatus.BAD_REQUEST, "Quantity is invalid"),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "Product does not exist"),
    PRODUCT_NOT_ACTIVE(HttpStatus.CONFLICT, "Product is inactive"),
    INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "Product stock is insufficient"),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "Order is missing or inaccessible"),
    ORDER_CANNOT_BE_CANCELLED(HttpStatus.CONFLICT, "Current order cannot be cancelled"),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "Order status transition is invalid"),
    PAYMENT_ALREADY_COMPLETED(HttpStatus.CONFLICT, "Order has already been paid"),
    ORDER_CANNOT_BE_PAID(HttpStatus.CONFLICT, "Current order cannot be paid"),
    REFUND_ALREADY_COMPLETED(HttpStatus.CONFLICT, "Refund has already been completed"),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "User does not have permission");

    private final HttpStatus status;
    private final String defaultMessage;
}
