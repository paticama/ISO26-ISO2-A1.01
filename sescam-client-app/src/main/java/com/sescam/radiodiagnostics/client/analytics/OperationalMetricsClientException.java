package com.sescam.radiodiagnostics.client.analytics;

import java.util.List;

/** Error returned by the UC-PHY-06 server API (operational metrics on orders), translated for the view. */
public class OperationalMetricsClientException extends RuntimeException {

    public enum Kind {
        FORBIDDEN, INVALID_DATA, SOURCE_UNAVAILABLE, EXPORT_FAILED, FAILED, SERVER_UNREACHABLE
    }

    private final Kind kind;
    private final List<String> invalidFields;

    public OperationalMetricsClientException(Kind kind, String message) {
        this(kind, message, List.of(), null);
    }

    public OperationalMetricsClientException(Kind kind, String message, List<String> invalidFields, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.invalidFields = List.copyOf(invalidFields);
    }

    public Kind getKind() {
        return kind;
    }

    /** Names of the filters the server rejected; empty for any other kind. */
    public List<String> getInvalidFields() {
        return invalidFields;
    }

    /** True when the physician can simply send the same request again. */
    public boolean canRetry() {
        return kind == Kind.SOURCE_UNAVAILABLE || kind == Kind.EXPORT_FAILED || kind == Kind.FAILED
                || kind == Kind.SERVER_UNREACHABLE;
    }
}
