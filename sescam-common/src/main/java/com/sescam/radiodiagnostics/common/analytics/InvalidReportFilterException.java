package com.sescam.radiodiagnostics.common.analytics;

import java.util.List;

/** Thrown when operational report filters or period parameters are invalid (400, A2). */
public class InvalidReportFilterException extends OperationalReportException {

    private final List<String> invalidFields;

    public InvalidReportFilterException(String message, List<String> invalidFields) {
        super(OperationalReportErrorCode.INVALID_REPORT_FILTER, message);
        this.invalidFields = invalidFields == null ? List.of() : List.copyOf(invalidFields);
    }

    public List<String> getInvalidFields() {
        return invalidFields;
    }
}
