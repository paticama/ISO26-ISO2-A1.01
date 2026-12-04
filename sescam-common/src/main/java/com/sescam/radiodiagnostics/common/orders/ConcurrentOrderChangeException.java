package com.sescam.radiodiagnostics.common.orders;

/**
 * The order changed since the physician read it (stale {@code expectedVersion}). HTTP 409; reload and retry.
 */
public class ConcurrentOrderChangeException extends RuntimeException {
    public ConcurrentOrderChangeException(String message) {
        super(message);
    }
}
