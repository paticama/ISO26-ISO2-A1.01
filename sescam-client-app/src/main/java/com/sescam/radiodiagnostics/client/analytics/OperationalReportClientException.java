package com.sescam.radiodiagnostics.client.analytics;

import java.util.List;

/** Client-side exception wrapping structured error responses from the C10 operational-reporting API. */
public class OperationalReportClientException extends RuntimeException {

    private final int status;
    private final String code;
    private final List<String> invalidFields;

    public OperationalReportClientException(int status, String code, String message, List<String> invalidFields) {
        super(message);
        this.status = status;
        this.code = code;
        this.invalidFields = invalidFields == null ? List.of() : List.copyOf(invalidFields);
    }

    public int getStatus() { return status; }
    public String getCode() { return code; }
    public List<String> getInvalidFields() { return invalidFields; }
}
