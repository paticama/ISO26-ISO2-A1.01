package com.sescam.radiodiagnostics.client.orders;

import java.util.List;

/**
 * Error returned by the UC-PHY-03 server API (order tracking and execution schedules), translated for the view.
 */
public class OrderTrackingClientException extends RuntimeException {

    public enum Kind {
        FORBIDDEN, INVALID_DATA, NOT_FOUND, NOT_MODIFIABLE, CONCURRENT_MODIFICATION, APPOINTMENT_NOT_RELEASED,
        SCHEDULES_UNAVAILABLE, FAILED, SERVER_UNREACHABLE
    }

    private final Kind kind;
    private final List<String> invalidFields;

    public OrderTrackingClientException(Kind kind, String message) {
        this(kind, message, List.of(), null);
    }

    public OrderTrackingClientException(Kind kind, String message, List<String> invalidFields, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.invalidFields = List.copyOf(invalidFields);
    }

    public Kind getKind() {
        return kind;
    }

    /** Names of the fields the server rejected; empty for any other kind. */
    public List<String> getInvalidFields() {
        return invalidFields;
    }

    /** True when the order changed since it was displayed: the physician must reload it before trying again. */
    public boolean needsReload() {
        return kind == Kind.CONCURRENT_MODIFICATION || kind == Kind.NOT_MODIFIABLE;
    }

    /** True when the physician can simply send the same request again. */
    public boolean canRetry() {
        return kind == Kind.FAILED || kind == Kind.SERVER_UNREACHABLE || kind == Kind.APPOINTMENT_NOT_RELEASED
                || kind == Kind.SCHEDULES_UNAVAILABLE;
    }
}
