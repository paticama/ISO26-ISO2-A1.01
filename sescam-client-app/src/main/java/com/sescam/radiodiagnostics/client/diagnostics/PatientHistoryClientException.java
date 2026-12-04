package com.sescam.radiodiagnostics.client.diagnostics;

/** Client-side exception wrapping UC-PAT-02 REST errors. */
public class PatientHistoryClientException extends RuntimeException {

    private final String code;
    private final int statusCode;

    public PatientHistoryClientException(String code, int statusCode, String message) {
        super(message);
        this.code = code;
        this.statusCode = statusCode;
    }

    public String getCode() {
        return code;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
