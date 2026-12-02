package com.sescam.radiodiagnostics.common.orders;

/**
 * 3a of UC-PHY-03: the order was already executed, reported or cancelled, so it cannot be modified or cancelled.
 * HTTP 409.
 */
public class OrderNotModifiableException extends RuntimeException {

    private final OrderStatus status;

    public OrderNotModifiableException(String message, OrderStatus status) {
        super(message);
        this.status = status;
    }

    public OrderStatus getStatus() {
        return status;
    }
}
