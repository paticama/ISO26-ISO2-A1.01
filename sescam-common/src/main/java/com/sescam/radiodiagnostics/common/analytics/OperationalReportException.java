package com.sescam.radiodiagnostics.common.analytics;

import java.util.Objects;

/** Base runtime exception for operational reporting failures (UC-AAD-06). */
public abstract class OperationalReportException extends RuntimeException {

    private final OperationalReportErrorCode code;

    protected OperationalReportException(OperationalReportErrorCode code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code must not be null");
    }

    protected OperationalReportException(OperationalReportErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = Objects.requireNonNull(code, "code must not be null");
    }

    public OperationalReportErrorCode getCode() {
        return code;
    }
}
