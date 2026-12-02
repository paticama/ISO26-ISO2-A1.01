package com.sescam.radiodiagnostics.common.orders;

/**
 * The order does not exist or was not prescribed by the requesting physician. HTTP 404.
 */
public class OrderNotFoundException extends RuntimeException {
    public OrderNotFoundException(String message) {
        super(message);
    }
}
